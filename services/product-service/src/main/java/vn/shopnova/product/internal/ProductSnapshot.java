package vn.shopnova.product.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import vn.shopnova.product.Product;
import vn.shopnova.product.ref.ShopSummary;

/** Ảnh chụp sản phẩm cho service khác (CONTRACTS.md §3). {@code shop*} lấy từ cache shop, null nếu hàng của Sàn. */
public record ProductSnapshot(
    UUID id,
    String name,
    String slug,
    String sku,
    BigDecimal price,
    BigDecimal salePrice,
    int stock,
    int soldCount,
    String thumbnailUrl,
    List<String> images,
    boolean isActive,
    String approvalStatus,
    UUID categoryId,
    UUID brandId,
    UUID shopId,
    UUID shopOwnerId,
    String shopName,
    String shopSlug,
    String shopStatus) {

  public static ProductSnapshot of(Product p, ShopSummary s) {
    return new ProductSnapshot(
        p.id, p.name, p.slug, p.sku, p.price, p.salePrice, p.stock, p.soldCount, p.thumbnailUrl,
        p.images, p.isActive, p.approvalStatus, p.categoryId, p.brandId, p.shopId,
        s == null ? null : s.ownerId(),
        s == null ? null : s.name(),
        s == null ? null : s.slug(),
        s == null ? null : s.status());
  }
}
