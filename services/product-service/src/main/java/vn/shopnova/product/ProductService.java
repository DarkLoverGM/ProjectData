package vn.shopnova.product;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.product.common.Patch;
import vn.shopnova.product.common.Slugs;
import vn.shopnova.product.ProductRelations.Rel;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.product.ref.BrandSummary;
import vn.shopnova.product.ref.CategorySummary;
import vn.shopnova.product.ref.RefDataClient;
import vn.shopnova.product.ref.ShopSummary;
import vn.shopnova.product.ref.SpecField;

@Service
public class ProductService {

  public static final Set<String> APPROVAL_STATUSES =
      Set.of(Product.PENDING, Product.APPROVED, Product.REJECTED);

  public static final String PRODUCT_DELETED = "product.deleted";
  public static final String PRODUCT_RESTORED = "product.restored";
  public static final String PRODUCT_PURGED = "product.purged";

  private final ProductRepository products;
  private final RefDataClient refs;
  private final ProductRelations relations;
  private final OutboxEventPublisher events;

  public ProductService(
      ProductRepository products,
      RefDataClient refs,
      ProductRelations relations,
      OutboxEventPublisher events) {
    this.products = products;
    this.refs = refs;
    this.relations = relations;
    this.events = events;
  }

  // ------------------------------------------------------------------ đọc

  @Transactional(readOnly = true)
  public Product findOne(String idOrSlug) {
    Product p =
        (Slugs.isUuid(idOrSlug)
                ? products.findByIdAndDeletedAtIsNull(UUID.fromString(idOrSlug))
                : products.findBySlugAndDeletedAtIsNull(idOrSlug))
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
    return relations.attach(p, Rel.CATEGORY, Rel.BRAND, Rel.SHOP);
  }

  private Product findActive(UUID id) {
    return products.findByIdAndDeletedAtIsNull(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
  }

  @Transactional(readOnly = true)
  public List<Product> findTrash() {
    return products.findByDeletedAtIsNotNullOrderByDeletedAtDesc();
  }

  /** Seller: sản phẩm thuộc shop của mình (kèm category, brand). */
  @Transactional(readOnly = true)
  public List<Product> findMyShopProducts(UUID ownerId) {
    ShopSummary shop = refs.shopByOwner(ownerId);
    if (shop == null) return List.of();
    return relations.attach(
        new ArrayList<>(products.findByShopIdAndDeletedAtIsNullOrderByCreatedAtDesc(shop.id())),
        Rel.CATEGORY,
        Rel.BRAND);
  }

  // ------------------------------------------------------------------ ghi

  @Transactional
  public Product create(ProductBody dto) {
    Product p = buildNew(dto);
    if (products.existsBySlug(p.slug)) throw ApiException.conflict("Slug sản phẩm đã tồn tại");
    products.saveAndFlush(p);
    return findOne(p.id.toString());
  }

  /** Seller: đăng bán sản phẩm mới (gắn shopId, chờ Admin duyệt). */
  @Transactional
  public Product createForSeller(UUID ownerId, ProductBody dto) {
    ShopSummary shop = refs.shopByOwner(ownerId);
    if (shop == null || !ShopSummary.APPROVED.equals(shop.status())) {
      throw ApiException.forbidden("Gian hàng của bạn chưa được duyệt hoặc đang bị đình chỉ");
    }
    Product p = buildNew(dto);
    if (products.existsBySlug(p.slug)) throw ApiException.conflict("Slug sản phẩm đã tồn tại");
    p.shopId = shop.id();
    p.approvalStatus = Product.PENDING;
    products.saveAndFlush(p);
    return findOne(p.id.toString());
  }

  private Product buildNew(ProductBody dto) {
    String slug =
        dto.slug != null ? Slugs.slugify(dto.slug) : Slugs.slugify(dto.name) + "-" + Slugs.base36Now();
    String sku = dto.sku == null ? "" : dto.sku.strip().toUpperCase();
    if (sku.isEmpty()) {
      sku = generateUniqueSku(dto.name);
    } else if (products.existsBySku(sku)) {
      throw ApiException.conflict("Mã SKU đã tồn tại");
    }
    String categoryId = Patch.value(dto.categoryId);
    String brandId = Patch.value(dto.brandId);
    Map<String, Object> specs =
        prepareSpecs(Slugs.uuidOrNull(categoryId), dto.specs == null ? Map.of() : dto.specs, true);
    if (brandId != null) assertBrandExists(UUID.fromString(brandId));

    Product p = new Product();
    p.name = dto.name;
    p.slug = slug;
    p.sku = sku;
    if (dto.description != null) p.description = dto.description;
    p.price = dto.price;
    p.salePrice = Patch.value(dto.salePrice);
    if (dto.stock != null) p.stock = dto.stock;
    p.images = dto.images == null ? new ArrayList<>() : new ArrayList<>(dto.images);
    String thumb = Patch.value(dto.thumbnailUrl);
    p.thumbnailUrl = thumb != null ? thumb : p.images.isEmpty() ? null : p.images.get(0);
    p.categoryId = Slugs.uuidOrNull(categoryId);
    p.brandId = Slugs.uuidOrNull(brandId);
    if (dto.isActive != null) p.isActive = dto.isActive;
    if (dto.isFeatured != null) p.isFeatured = dto.isFeatured;
    p.specs = new LinkedHashMap<>(specs);
    return p;
  }

  private String generateUniqueSku(String name) {
    String prefix = Slugs.slugify(name).replace("-", "");
    prefix = prefix.substring(0, Math.min(3, prefix.length())).toUpperCase();
    if (prefix.isEmpty()) prefix = "PRD";
    String candidate;
    do {
      StringBuilder rand = new StringBuilder();
      for (int i = 0; i < 5; i++) {
        rand.append(Character.forDigit(ThreadLocalRandom.current().nextInt(36), 36));
      }
      candidate = prefix + "-" + rand.toString().toUpperCase();
    } while (products.existsBySku(candidate));
    return candidate;
  }

  /** Thương hiệu phải tồn tại và chưa xóa mềm (hỏi brand-service; lỗi → 503). */
  private void assertBrandExists(UUID brandId) {
    BrandSummary brand = refs.brandFresh(brandId);
    if (brand == null || brand.deleted()) {
      throw ApiException.badRequest("Thương hiệu không tồn tại");
    }
  }

  /** Kiểm tra specs theo mẫu thông số của danh mục (lấy tươi từ category-service; lỗi → 503). */
  private Map<String, Object> prepareSpecs(UUID categoryId, Map<String, Object> specs, boolean strict) {
    List<SpecField> fields = List.of();
    if (categoryId != null) {
      CategorySummary category = refs.categoryFresh(categoryId);
      if (category == null || category.deleted()) throw ApiException.badRequest("Danh mục không tồn tại");
      fields = category.fields();
    }
    return ProductSpecs.normalize(specs, fields, strict);
  }

  /**
   * specs mới khi cập nhật: gửi specs → kiểm tra chặt; chỉ đổi danh mục → giữ specs cũ, bỏ những
   * giá trị không hợp mẫu mới. null = không đổi.
   */
  private Map<String, Object> specsForUpdate(Product existing, ProductBody dto) {
    UUID newCategory = Slugs.uuidOrNull(Patch.value(dto.categoryId));
    boolean categoryChanged =
        Patch.present(dto.categoryId) && !Objects.equals(newCategory, existing.categoryId);
    if (dto.specs == null && !categoryChanged) return null;
    return prepareSpecs(
        Patch.present(dto.categoryId) ? newCategory : existing.categoryId,
        dto.specs != null ? dto.specs : existing.specs == null ? Map.of() : existing.specs,
        dto.specs != null);
  }

  /** Gán các trường có trong body (PATCH). */
  private void applyUpdate(Product p, ProductBody dto, Map<String, Object> specs) {
    if (dto.name != null) p.name = dto.name;
    if (dto.description != null) p.description = dto.description;
    if (dto.price != null) p.price = dto.price;
    if (Patch.present(dto.salePrice)) p.salePrice = Patch.value(dto.salePrice);
    if (dto.stock != null) p.stock = dto.stock;
    if (Patch.present(dto.thumbnailUrl)) p.thumbnailUrl = Patch.value(dto.thumbnailUrl);
    if (dto.images != null) p.images = new ArrayList<>(dto.images);
    if (Patch.present(dto.categoryId)) p.categoryId = Slugs.uuidOrNull(Patch.value(dto.categoryId));
    if (Patch.present(dto.brandId)) {
      UUID brandId = Slugs.uuidOrNull(Patch.value(dto.brandId));
      if (brandId != null && !brandId.equals(p.brandId)) assertBrandExists(brandId);
      p.brandId = brandId;
    }
    if (dto.isActive != null) p.isActive = dto.isActive;
    if (dto.isFeatured != null) p.isFeatured = dto.isFeatured;
    if (specs != null) p.specs = new LinkedHashMap<>(specs);
  }

  private String checkedSlug(Product existing, ProductBody dto) {
    String slug = dto.slug != null && !dto.slug.isEmpty() ? Slugs.slugify(dto.slug) : existing.slug;
    if (!slug.equals(existing.slug) && products.existsBySlug(slug)) {
      throw ApiException.conflict("Slug sản phẩm đã tồn tại");
    }
    return slug;
  }

  private void checkSku(Product existing, ProductBody dto) {
    if (dto.sku != null && !dto.sku.isEmpty() && !dto.sku.equals(existing.sku)) {
      if (products.existsBySku(dto.sku)) throw ApiException.conflict("Mã SKU đã tồn tại");
      existing.sku = dto.sku;
    }
  }

  @Transactional
  public Product update(UUID id, ProductBody dto) {
    Product existing = findActive(id);
    checkSku(existing, dto);
    String slug = checkedSlug(existing, dto);
    Map<String, Object> specs = specsForUpdate(existing, dto);
    existing.slug = slug;
    applyUpdate(existing, dto, specs);
    products.saveAndFlush(existing);
    return findOne(id.toString());
  }

  /** Seller: cập nhật sản phẩm / tồn kho của chính shop mình. */
  @Transactional
  public Product updateForSeller(UUID ownerId, UUID id, ProductBody dto) {
    ShopSummary shop = refs.shopByOwner(ownerId);
    Product product = findActive(id);
    if (shop == null || !shop.id().equals(product.shopId)) {
      throw ApiException.forbidden("Bạn không có quyền sửa sản phẩm của gian hàng khác");
    }
    checkSku(product, dto);
    String slug = checkedSlug(product, dto);
    Map<String, Object> specs = specsForUpdate(product, dto);
    product.slug = slug;
    applyUpdate(product, dto, specs);
    products.saveAndFlush(product);
    return findOne(id.toString());
  }

  /** Admin/Staff: duyệt hoặc từ chối sản phẩm C2C. */
  @Transactional
  public Product approve(UUID id, String status) {
    String next = status == null ? Product.APPROVED : status;
    if (!APPROVAL_STATUSES.contains(next)) {
      throw ApiException.badRequest("status must be one of the following values: pending, approved, rejected");
    }
    Product p = findActive(id);
    p.approvalStatus = next;
    products.saveAndFlush(p);
    return findOne(id.toString());
  }

  /**
   * Xóa mềm. Bình luận (review-service) và đăng ký sự kiện (campaign-service) không nằm trong DB này:
   * phát {@code product.deleted {productId, deletedAt}} qua outbox trong CÙNG transaction — review xóa mềm
   * bình luận với đúng mốc deletedAt, campaign chuyển đăng ký pending/approved → rejected.
   */
  @Transactional
  public Map<String, Object> remove(UUID id) {
    Product p = findActive(id);
    // Cắt về micro giây để so khớp chính xác với timestamptz khi khôi phục
    Instant deletedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    p.deletedAt = deletedAt;
    products.saveAndFlush(p);
    events.publish(PRODUCT_DELETED, Map.of("productId", id, "deletedAt", deletedAt));
    return Map.of("success", true);
  }

  private Product findDeleted(UUID id) {
    return products.findByIdAndDeletedAtIsNotNull(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm trong thùng rác"));
  }

  /**
   * Khôi phục: chặn 409 nếu danh mục / thương hiệu đang bị xóa mềm (hỏi category/brand-service, lỗi → 503).
   * Phát {@code product.restored {productId, deletedAt}} (mốc đã xóa) để review-service chỉ khôi phục
   * bình luận bị xóa cùng lúc với sản phẩm.
   */
  @Transactional
  public Product restore(UUID id) {
    Product item = findDeleted(id);
    if (item.categoryId != null) {
      CategorySummary c = refs.categoryFresh(item.categoryId);
      if (c != null && c.deleted()) {
        throw ApiException.conflict(
            "Danh mục \"" + c.name() + "\" của sản phẩm đang bị xóa, hãy khôi phục danh mục trước");
      }
    }
    if (item.brandId != null) {
      BrandSummary b = refs.brandFresh(item.brandId);
      if (b != null && b.deleted()) {
        throw ApiException.conflict(
            "Thương hiệu \"" + b.name() + "\" của sản phẩm đang bị xóa, hãy khôi phục thương hiệu trước");
      }
    }
    Instant deletedAt = item.deletedAt.truncatedTo(ChronoUnit.MICROS);
    item.deletedAt = null;
    products.saveAndFlush(item);
    events.publish(PRODUCT_RESTORED, Map.of("productId", id, "deletedAt", deletedAt));
    return findOne(id.toString());
  }

  /**
   * Xóa vĩnh viễn (chỉ bản ghi trong thùng rác). Thay cho ON DELETE CASCADE giữa các bảng cũ: phát
   * {@code product.purged} — review xóa hẳn bình luận, campaign xóa đăng ký.
   */
  @Transactional
  public Map<String, Object> forceRemove(UUID id) {
    products.delete(findDeleted(id));
    products.flush();
    events.publish(PRODUCT_PURGED, Map.of("productId", id));
    return Map.of("success", true);
  }
}
