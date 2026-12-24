package vn.shopnova.category;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.category.client.ProductClient;
import vn.shopnova.category.common.Patch;
import vn.shopnova.category.common.Slugs;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;

@Service
public class CategoryService {

  /** Cache danh sách public (GET /api/categories), key = onlyActive. Xóa ở {@link CategoryController} sau khi ghi. */
  public static final String LIST_CACHE = "categories";
  public static final String CHANGED_EVENT = "category.changed";

  private static final Sort ORDER = Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("name"));
  private static final Comparator<Category> CHILD_ORDER =
      Comparator.comparingInt((Category c) -> c.sortOrder).thenComparing(c -> c.name);

  private final CategoryRepository categories;
  private final ProductClient products;
  private final OutboxEventPublisher events;

  public CategoryService(CategoryRepository categories, ProductClient products, OutboxEventPublisher events) {
    this.categories = categories;
    this.products = products;
    this.events = events;
  }

  /** Trả ArrayList (không phải List.of / toList()) để giá trị cache đọc lại được từ Redis. */
  @Cacheable(cacheNames = LIST_CACHE, key = "#onlyActive")
  @Transactional(readOnly = true)
  public List<CategoryTreeDto> findAll(boolean onlyActive) {
    List<Category> list =
        onlyActive
            ? categories.findByIsActiveTrueAndDeletedAtIsNull(ORDER)
            : categories.findByDeletedAtIsNull(ORDER);
    return withTree(list);
  }

  @Transactional(readOnly = true)
  public CategoryTreeDto findOne(String idOrSlug) {
    Category c =
        (Slugs.isUuid(idOrSlug)
                ? categories.findByIdAndDeletedAtIsNull(UUID.fromString(idOrSlug))
                : categories.findBySlugAndDeletedAtIsNull(idOrSlug))
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
    return withTree(List.of(c)).get(0);
  }

  /** Gắn quan hệ parent / children (chỉ cột, như TypeORM relations) — 2 truy vấn cho cả danh sách. */
  private List<CategoryTreeDto> withTree(List<Category> list) {
    List<CategoryTreeDto> out = new ArrayList<>();
    if (list.isEmpty()) return out;
    Set<UUID> ids = list.stream().map(c -> c.id).collect(Collectors.toSet());
    Set<UUID> parentIds = new HashSet<>();
    list.forEach(c -> { if (c.parentId != null) parentIds.add(c.parentId); });
    Map<UUID, Category> parents =
        parentIds.isEmpty()
            ? Map.of()
            : categories.findByIdInAndDeletedAtIsNull(parentIds).stream()
                .collect(Collectors.toMap(c -> c.id, Function.identity()));
    Map<UUID, List<Category>> children = new LinkedHashMap<>();
    for (Category child : categories.findByParentIdInAndDeletedAtIsNull(ids)) {
      children.computeIfAbsent(child.parentId, k -> new ArrayList<>()).add(child);
    }
    for (Category c : list) {
      Category parent = c.parentId == null ? null : parents.get(c.parentId);
      List<CategoryDto> kids =
          children.getOrDefault(c.id, List.of()).stream()
              .sorted(CHILD_ORDER)
              .map(CategoryDto::of)
              .collect(Collectors.toCollection(ArrayList::new));
      out.add(CategoryTreeDto.of(c, parent == null ? null : CategoryDto.of(parent), kids));
    }
    return out;
  }

  @Transactional
  public CategoryDto create(CategoryBody dto) {
    String slug = Slugs.slugify(dto.slug != null ? dto.slug : dto.name);
    if (categories.existsBySlug(slug)) {
      throw ApiException.conflict("Slug danh mục đã tồn tại");
    }
    String parentId = Patch.value(dto.parentId);
    if (parentId != null) findOne(parentId);

    Category c = new Category();
    c.name = dto.name;
    c.slug = slug;
    c.description = Patch.value(dto.description);
    c.imageUrl = Patch.value(dto.imageUrl);
    c.parentId = Slugs.uuidOrNull(parentId);
    if (dto.isActive != null) c.isActive = dto.isActive;
    if (dto.sortOrder != null) c.sortOrder = dto.sortOrder;
    c.specFields = SpecFieldNormalizer.normalize(dto.specFields);
    categories.saveAndFlush(c);
    publishChanged(c.id);
    return CategoryDto.of(c);
  }

  @Transactional
  public CategoryTreeDto update(UUID id, CategoryBody dto) {
    Category existing =
        categories.findByIdAndDeletedAtIsNull(id)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
    String slug =
        dto.slug != null && !dto.slug.isEmpty()
            ? Slugs.slugify(dto.slug)
            : dto.name != null && !dto.name.isEmpty() ? Slugs.slugify(dto.name) : existing.slug;
    if (!slug.equals(existing.slug) && categories.existsBySlug(slug)) {
      throw ApiException.conflict("Slug danh mục đã tồn tại");
    }
    String parentId = Patch.value(dto.parentId);
    if (parentId != null) assertValidParent(id, UUID.fromString(parentId));

    if (dto.name != null) existing.name = dto.name;
    existing.slug = slug;
    if (Patch.present(dto.description)) existing.description = Patch.value(dto.description);
    if (Patch.present(dto.imageUrl)) existing.imageUrl = Patch.value(dto.imageUrl);
    if (Patch.present(dto.parentId)) existing.parentId = Slugs.uuidOrNull(parentId);
    if (dto.isActive != null) existing.isActive = dto.isActive;
    if (dto.sortOrder != null) existing.sortOrder = dto.sortOrder;
    if (dto.specFields != null) existing.specFields = SpecFieldNormalizer.normalize(dto.specFields);
    categories.saveAndFlush(existing);
    publishChanged(id);
    return findOne(id.toString());
  }

  /** Danh mục cha phải tồn tại và không được là chính nó / con cháu của nó (tránh vòng lặp). */
  private void assertValidParent(UUID id, UUID parentId) {
    Category parent =
        categories.findByIdAndDeletedAtIsNull(parentId)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục cha"));
    Set<UUID> visited = new HashSet<>();
    for (Category cur = parent; cur != null && visited.add(cur.id); ) {
      if (cur.id.equals(id)) {
        throw ApiException.conflict(
            "Không thể chọn chính danh mục này hoặc danh mục con của nó làm danh mục cha");
      }
      cur = cur.parentId == null ? null : categories.findByIdAndDeletedAtIsNull(cur.parentId).orElse(null);
    }
  }

  /**
   * Xóa mềm: chặn (409) nếu còn danh mục con (bảng của mình) hoặc sản phẩm (hỏi product-service qua
   * API nội bộ; product-service lỗi → 503, không xóa).
   */
  @Transactional
  public Map<String, Object> remove(UUID id) {
    Category c =
        categories.findByIdAndDeletedAtIsNull(id)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
    long childCount = categories.countByParentIdAndDeletedAtIsNull(id);
    long productCount = products.countByCategory(id);
    if (productCount > 0 || childCount > 0) {
      throw ApiException.conflict(
          "Không thể xóa danh mục đang được sử dụng ("
              + productCount + " sản phẩm, " + childCount + " danh mục con)");
    }
    c.deletedAt = Instant.now();
    categories.save(c);
    publishChanged(id);
    return Map.of("success", true);
  }

  @Transactional(readOnly = true)
  public List<CategoryDto> findTrash() {
    return categories.findByDeletedAtIsNotNullOrderByDeletedAtDesc().stream().map(CategoryDto::of).toList();
  }

  private Category findDeleted(UUID id) {
    return categories.findByIdAndDeletedAtIsNotNull(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục trong thùng rác"));
  }

  @Transactional
  public CategoryTreeDto restore(UUID id) {
    Category item = findDeleted(id);
    if (item.parentId != null) {
      categories.findById(item.parentId)
          .filter(p -> p.deletedAt != null)
          .ifPresent(p -> {
            throw ApiException.conflict(
                "Danh mục cha \"" + p.name + "\" đang bị xóa, hãy khôi phục danh mục cha trước");
          });
    }
    item.deletedAt = null;
    categories.saveAndFlush(item);
    publishChanged(id);
    return findOne(id.toString());
  }

  /**
   * Xóa vĩnh viễn (chỉ với bản ghi trong thùng rác). FK nội bộ {@code parentId} SET NULL do DB lo;
   * sản phẩm (DB khác) tham chiếu tới danh mục này được product-service gỡ khi nhận
   * {@code category.changed} và thấy danh mục không còn tồn tại.
   */
  @Transactional
  public Map<String, Object> forceRemove(UUID id) {
    categories.delete(findDeleted(id));
    categories.flush();
    publishChanged(id);
    return Map.of("success", true);
  }

  // ------------------------------------------------------------------ nội bộ

  @Transactional(readOnly = true)
  public CategoryDto internalGet(UUID id) {
    return categories.findById(id).map(CategoryDto::of)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy danh mục"));
  }

  @Transactional(readOnly = true)
  public List<CategoryDto> internalBatch(List<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    return categories.findAllById(new HashSet<>(ids)).stream().map(CategoryDto::of).toList();
  }

  private void publishChanged(UUID id) {
    events.publish(CHANGED_EVENT, Map.of("categoryId", id));
  }
}
