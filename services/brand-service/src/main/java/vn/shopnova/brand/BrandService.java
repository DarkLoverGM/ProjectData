package vn.shopnova.brand;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.brand.client.ProductClient;
import vn.shopnova.brand.common.Patch;
import vn.shopnova.brand.common.Slugs;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;

@Service
public class BrandService {

  /** Cache danh sách public (GET /api/brands), key = onlyActive. Xóa ở {@link BrandController} sau khi ghi. */
  public static final String LIST_CACHE = "brands";
  public static final String CHANGED_EVENT = "brand.changed";

  private final BrandRepository brands;
  private final ProductClient products;
  private final OutboxEventPublisher events;

  public BrandService(BrandRepository brands, ProductClient products, OutboxEventPublisher events) {
    this.brands = brands;
    this.products = products;
    this.events = events;
  }

  /** Trả ArrayList (không phải List.of / toList()) để giá trị cache đọc lại được từ Redis. */
  @Cacheable(cacheNames = LIST_CACHE, key = "#onlyActive")
  @Transactional(readOnly = true)
  public List<BrandDto> findAll(boolean onlyActive) {
    Sort sort = Sort.by("name");
    return (onlyActive
            ? brands.findByIsActiveTrueAndDeletedAtIsNull(sort)
            : brands.findByDeletedAtIsNull(sort))
        .stream().map(BrandDto::of).collect(Collectors.toCollection(ArrayList::new));
  }

  @Transactional(readOnly = true)
  public BrandDto findOne(String idOrSlug) {
    return BrandDto.of(findEntity(idOrSlug));
  }

  private Brand findEntity(String idOrSlug) {
    return (Slugs.isUuid(idOrSlug)
            ? brands.findByIdAndDeletedAtIsNull(UUID.fromString(idOrSlug))
            : brands.findBySlugAndDeletedAtIsNull(idOrSlug))
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy thương hiệu"));
  }

  @Transactional
  public BrandDto create(BrandBody dto) {
    String slug = Slugs.slugify(dto.slug != null ? dto.slug : dto.name);
    if (brands.existsByName(dto.name)) {
      throw ApiException.conflict("Tên thương hiệu đã tồn tại");
    }
    if (brands.existsBySlug(slug)) {
      throw ApiException.conflict("Slug thương hiệu đã tồn tại");
    }
    Brand b = new Brand();
    b.name = dto.name;
    b.slug = slug;
    b.logoUrl = Patch.value(dto.logoUrl);
    b.description = Patch.value(dto.description);
    b.website = Patch.value(dto.website);
    if (dto.isActive != null) b.isActive = dto.isActive;
    brands.saveAndFlush(b);
    publishChanged(b.id);
    return BrandDto.of(b);
  }

  @Transactional
  public BrandDto update(UUID id, BrandBody dto) {
    Brand existing = findEntity(id.toString());
    String slug =
        dto.slug != null && !dto.slug.isEmpty()
            ? Slugs.slugify(dto.slug)
            : dto.name != null && !dto.name.isEmpty() ? Slugs.slugify(dto.name) : existing.slug;
    if (!slug.equals(existing.slug) && brands.existsBySlug(slug)) {
      throw ApiException.conflict("Slug thương hiệu đã tồn tại");
    }
    if (dto.name != null && !dto.name.equals(existing.name) && brands.existsByName(dto.name)) {
      throw ApiException.conflict("Tên thương hiệu đã tồn tại");
    }
    if (dto.name != null) existing.name = dto.name;
    existing.slug = slug;
    if (Patch.present(dto.logoUrl)) existing.logoUrl = Patch.value(dto.logoUrl);
    if (Patch.present(dto.description)) existing.description = Patch.value(dto.description);
    if (Patch.present(dto.website)) existing.website = Patch.value(dto.website);
    if (dto.isActive != null) existing.isActive = dto.isActive;
    brands.saveAndFlush(existing);
    publishChanged(id);
    return BrandDto.of(existing);
  }

  /** Xóa mềm: chặn (409) nếu còn sản phẩm dùng (hỏi product-service; lỗi → 503, không xóa). */
  @Transactional
  public Map<String, Object> remove(UUID id) {
    Brand b = findEntity(id.toString());
    long productCount = products.countByBrand(id);
    if (productCount > 0) {
      throw ApiException.conflict(
          "Không thể xóa thương hiệu đang được sử dụng (" + productCount + " sản phẩm)");
    }
    b.deletedAt = Instant.now();
    brands.save(b);
    publishChanged(id);
    return Map.of("success", true);
  }

  @Transactional(readOnly = true)
  public List<BrandDto> findTrash() {
    return brands.findByDeletedAtIsNotNullOrderByDeletedAtDesc().stream().map(BrandDto::of).toList();
  }

  private Brand findDeleted(UUID id) {
    return brands.findByIdAndDeletedAtIsNotNull(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy thương hiệu trong thùng rác"));
  }

  @Transactional
  public BrandDto restore(UUID id) {
    Brand b = findDeleted(id);
    b.deletedAt = null;
    brands.saveAndFlush(b);
    publishChanged(id);
    return BrandDto.of(b);
  }

  /**
   * Xóa vĩnh viễn (chỉ bản ghi trong thùng rác). Sản phẩm (DB khác) tham chiếu thương hiệu này được
   * product-service gỡ ({@code brandId = null}) khi nhận {@code brand.changed} và thấy nó không còn.
   */
  @Transactional
  public Map<String, Object> forceRemove(UUID id) {
    brands.delete(findDeleted(id));
    brands.flush();
    publishChanged(id);
    return Map.of("success", true);
  }

  // ------------------------------------------------------------------ nội bộ

  @Transactional(readOnly = true)
  public BrandDto internalGet(UUID id) {
    return brands.findById(id).map(BrandDto::of)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy thương hiệu"));
  }

  @Transactional(readOnly = true)
  public List<BrandDto> internalBatch(List<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    return brands.findAllById(new HashSet<>(ids)).stream().map(BrandDto::of).toList();
  }

  private void publishChanged(UUID id) {
    events.publish(CHANGED_EVENT, Map.of("brandId", id));
  }
}
