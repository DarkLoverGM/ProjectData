package vn.shopnova.product.assistant;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * Một sản phẩm cho trợ lý AI (chỉ dữ liệu của bảng {@code products}). Tên danh mục / thương hiệu / shop
 * do assistant-service ghép từ service sở hữu (API Composition), ở đây chỉ trả id.
 */
public record AssistantProductRow(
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

  static final String COLUMNS =
      "p.id, p.slug, p.sku, p.name, p.description, p.price, p.\"salePrice\", p.stock, p.\"soldCount\","
          + " p.\"ratingAvg\", p.\"reviewCount\", p.\"thumbnailUrl\", p.images[1] AS \"firstImage\","
          + " p.\"isActive\", p.\"approvalStatus\", p.\"categoryId\", p.\"brandId\", p.\"shopId\"";

  static AssistantProductRow map(ResultSet rs, int i) throws SQLException {
    return new AssistantProductRow(
        rs.getObject("id", UUID.class),
        rs.getString("slug"),
        rs.getString("sku"),
        rs.getString("name"),
        rs.getString("description"),
        rs.getBigDecimal("price"),
        rs.getBigDecimal("salePrice"),
        rs.getInt("stock"),
        rs.getInt("soldCount"),
        rs.getDouble("ratingAvg"),
        rs.getInt("reviewCount"),
        rs.getString("thumbnailUrl"),
        rs.getString("firstImage"),
        rs.getBoolean("isActive"),
        rs.getString("approvalStatus"),
        rs.getObject("categoryId", UUID.class),
        rs.getObject("brandId", UUID.class),
        rs.getObject("shopId", UUID.class));
  }
}
