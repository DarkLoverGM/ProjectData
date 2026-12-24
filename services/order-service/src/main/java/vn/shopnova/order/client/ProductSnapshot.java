package vn.shopnova.order.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Bản chụp sản phẩm từ product-service {@code POST /internal/products/lookup} (docs/CONTRACTS.md §3). */
@JsonIgnoreProperties(ignoreUnknown = true)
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
    @JsonProperty("isActive") boolean isActive,
    String approvalStatus,
    UUID categoryId,
    UUID brandId,
    UUID shopId,
    UUID shopOwnerId,
    String shopName,
    String shopSlug,
    String shopStatus) {

  /** salePrice ?? price */
  public BigDecimal effectivePrice() {
    return salePrice != null ? salePrice : price;
  }

  /** thumbnailUrl ?? images[0] ?? null */
  public String image() {
    if (thumbnailUrl != null) return thumbnailUrl;
    return images != null && !images.isEmpty() ? images.get(0) : null;
  }
}
