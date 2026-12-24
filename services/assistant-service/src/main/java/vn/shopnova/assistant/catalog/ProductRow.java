package vn.shopnova.assistant.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.UUID;

/** Sản phẩm nhận từ product-service ({@code /internal/assistant/products/**}) — chỉ dữ liệu bảng products. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductRow(
    UUID id,
    String slug,
    String sku,
    String name,
    String description,
    BigDecimal price,
    BigDecimal salePrice,
    int stock,
    int soldCount,
    double ratingAvg,
    int reviewCount,
    String thumbnailUrl,
    String firstImage,
    boolean isActive,
    String approvalStatus,
    UUID categoryId,
    UUID brandId,
    UUID shopId) {

  /** Đang bán = chưa xóa mềm (product-service đã lọc) + isActive + approved. */
  public boolean visible() {
    return isActive && "approved".equals(approvalStatus);
  }

  double effectivePrice() {
    return (salePrice != null ? salePrice : price).doubleValue();
  }
}
