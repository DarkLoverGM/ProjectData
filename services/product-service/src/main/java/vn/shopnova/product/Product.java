package vn.shopnova.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.shopnova.product.common.SoftDeletableEntity;

/** Sản phẩm. Quan hệ JSON khi được load: {@code category}, {@code brand}, {@code shop}. */
@Entity
@Table(
    name = "products",
    indexes = {
      @Index(name = "uq_products_slug", columnList = "slug", unique = true),
      @Index(name = "uq_products_sku", columnList = "sku", unique = true),
      @Index(name = "idx_products_category", columnList = "categoryId"),
      @Index(name = "idx_products_brand", columnList = "brandId"),
      @Index(name = "idx_products_shop", columnList = "shopId")
    })
public class Product extends SoftDeletableEntity {

  public static final String PENDING = "pending";
  public static final String APPROVED = "approved";
  public static final String REJECTED = "rejected";

  @Column(length = 200, nullable = false)
  public String name;

  @Column(length = 220, nullable = false)
  public String slug;

  @Column(length = 80, nullable = false)
  public String sku;

  @Column(columnDefinition = "text", nullable = false)
  public String description = "";

  @Column(precision = 12, scale = 2, nullable = false)
  public BigDecimal price;

  @Column(precision = 12, scale = 2)
  public BigDecimal salePrice;

  @Column(nullable = false)
  public int stock = 0;

  @Column(nullable = false)
  public int soldCount = 0;

  @Column
  public String thumbnailUrl;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(columnDefinition = "text[]", nullable = false)
  public List<String> images = new ArrayList<>();

  /** Thông số {key: giá trị} theo mẫu category.specFields (GIN index jsonb_path_ops). */
  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb", nullable = false)
  public Map<String, Object> specs = new LinkedHashMap<>();

  @Column(nullable = false)
  public double ratingAvg = 0;

  @Column(nullable = false)
  public int reviewCount = 0;

  @Column(nullable = false)
  public boolean isActive = true;

  @Column(nullable = false)
  public boolean isFeatured = false;

  @Column
  public UUID categoryId;

  @Column
  public UUID brandId;

  /** null = hàng do Sàn bán; có giá trị = hàng của Shop C2C */
  @Column
  public UUID shopId;

  @Column(length = 20, nullable = false)
  public String approvalStatus = APPROVED;
}
