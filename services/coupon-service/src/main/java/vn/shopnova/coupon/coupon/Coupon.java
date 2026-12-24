package vn.shopnova.coupon.coupon;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Mã giảm giá (bảng {@code coupon}, có xóa mềm {@code deletedAt}). shopId = null là mã của Sàn. */
@Entity
@Table(name = "coupon", indexes = @Index(name = "idx_coupon_shop", columnList = "shopId"))
public class Coupon {

  public enum DiscountType { percent, fixed }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  private Instant updatedAt;

  @Column(columnDefinition = "timestamptz")
  private Instant deletedAt;

  @Column(length = 50, nullable = false, unique = true)
  private String code;

  @Column(length = 255)
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, nullable = false)
  private DiscountType discountType = DiscountType.percent;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal discountValue;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal minOrderAmount = BigDecimal.ZERO;

  @Column(precision = 12, scale = 2)
  private BigDecimal maxDiscountAmount;

  /** null = không giới hạn số lượt dùng */
  private Integer usageLimit;

  @Column(nullable = false)
  private int usedCount;

  @Column(columnDefinition = "timestamptz")
  private Instant startDate;

  @Column(columnDefinition = "timestamptz")
  private Instant endDate;

  @Column(nullable = false)
  private boolean isActive = true;

  /** UUID shop bên shop-service (không có FK thật). */
  private UUID shopId;

  public UUID getId() { return id; }
  public void setId(UUID id) { this.id = id; }
  public Instant getCreatedAt() { return createdAt; }
  public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public Instant getDeletedAt() { return deletedAt; }
  public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
  public String getCode() { return code; }
  public void setCode(String code) { this.code = code; }
  public String getDescription() { return description; }
  public void setDescription(String description) { this.description = description; }
  public DiscountType getDiscountType() { return discountType; }
  public void setDiscountType(DiscountType discountType) { this.discountType = discountType; }
  public BigDecimal getDiscountValue() { return discountValue; }
  public void setDiscountValue(BigDecimal discountValue) { this.discountValue = discountValue; }
  public BigDecimal getMinOrderAmount() { return minOrderAmount; }
  public void setMinOrderAmount(BigDecimal minOrderAmount) { this.minOrderAmount = minOrderAmount; }
  public BigDecimal getMaxDiscountAmount() { return maxDiscountAmount; }
  public void setMaxDiscountAmount(BigDecimal maxDiscountAmount) { this.maxDiscountAmount = maxDiscountAmount; }
  public Integer getUsageLimit() { return usageLimit; }
  public void setUsageLimit(Integer usageLimit) { this.usageLimit = usageLimit; }
  public int getUsedCount() { return usedCount; }
  public void setUsedCount(int usedCount) { this.usedCount = usedCount; }
  public Instant getStartDate() { return startDate; }
  public void setStartDate(Instant startDate) { this.startDate = startDate; }
  public Instant getEndDate() { return endDate; }
  public void setEndDate(Instant endDate) { this.endDate = endDate; }

  @JsonProperty("isActive")
  public boolean getIsActive() { return isActive; }
  public void setIsActive(boolean active) { this.isActive = active; }
  public UUID getShopId() { return shopId; }
  public void setShopId(UUID shopId) { this.shopId = shopId; }
}
