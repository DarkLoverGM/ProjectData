package vn.shopnova.shop;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.shopnova.shop.common.BaseEntity;

/** Gian hàng C2C. {@code owner} (UserDto từ auth-service) được gắn khi cần. */
@Entity
@Table(
    name = "shop",
    indexes = {
      @Index(name = "uq_shop_owner", columnList = "ownerId", unique = true),
      @Index(name = "uq_shop_slug", columnList = "slug", unique = true)
    })
public class Shop extends BaseEntity {

  public static final String PENDING = "pending";
  public static final String APPROVED = "approved";
  public static final String SUSPENDED = "suspended";

  /** user.id ở auth-service (không có FK thật) */
  @Column(nullable = false)
  public UUID ownerId;

  @Column(length = 120, nullable = false)
  public String name;

  @Column(length = 150, nullable = false)
  public String slug;

  @Column
  public String logoUrl;

  @Column(columnDefinition = "text")
  public String description;

  @Column
  public String businessLicenseUrl;

  @Column(length = 20, nullable = false)
  public String status = PENDING;

  /** Điểm phạt uy tín (>= 10 tự đình chỉ) */
  @Column(nullable = false)
  public int penaltyPoints = 0;

  @Column(precision = 14, scale = 2, nullable = false)
  public BigDecimal escrowBalance = BigDecimal.ZERO;

  @Column(precision = 14, scale = 2, nullable = false)
  public BigDecimal availableBalance = BigDecimal.ZERO;

  @Column(nullable = false)
  public double ratingAvg = 5;
}
