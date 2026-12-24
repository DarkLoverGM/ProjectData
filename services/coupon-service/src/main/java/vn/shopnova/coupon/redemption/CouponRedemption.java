package vn.shopnova.coupon.redemption;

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

/**
 * Một lượt dùng mã giảm giá trong saga đặt hàng (bảng {@code coupon_redemption}).
 *
 * <ul>
 *   <li>{@code reserved}: order-service đã gọi {@code /internal/coupons/redeem} (usedCount đã +1), đơn chưa tạo xong.</li>
 *   <li>{@code confirmed}: đã nhận {@code order.placed} — có orderId/orderCode/orderCreatedAt (kho voucher hiển thị
 *       {@code usedOrder}).</li>
 *   <li>{@code released}: đã trả lượt (bù trừ saga, hủy đơn, hoặc job dọn reservation treo) — usedCount đã −1.</li>
 * </ul>
 *
 * Thay cho việc bản NestJS tính "đã dùng mã" từ bảng orders: coupon-service không đọc DB của order-service.
 * couponId/userId null chỉ ở bản ghi "bia mộ" (release tới trước redeem). userId, orderId là UUID của service khác.
 */
@Entity
@Table(
    name = "coupon_redemption",
    indexes = {
      @Index(name = "uq_coupon_redemption_reservation", columnList = "reservationId", unique = true),
      @Index(name = "idx_coupon_redemption_user", columnList = "userId, status"),
      @Index(name = "idx_coupon_redemption_coupon", columnList = "couponId"),
      @Index(name = "idx_coupon_redemption_status_created", columnList = "status, createdAt")
    })
public class CouponRedemption {

  public enum Status { reserved, confirmed, released }

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  private Instant updatedAt;

  private UUID couponId;

  private UUID userId;

  /** Mã saga do order-service sinh (cùng reservationId đặt chỗ tồn kho). */
  @Column(nullable = false)
  private UUID reservationId;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, nullable = false)
  private Status status = Status.reserved;

  /** Số tiền giảm đã tính lúc redeem (trả lại nguyên văn khi order-service gọi lại cùng reservationId). */
  @Column(precision = 12, scale = 2)
  private BigDecimal discountAmount;

  /** Đơn (đơn tách) đang giữ mã — điền khi nhận order.placed. */
  private UUID orderId;

  @Column(length = 40)
  private String orderCode;

  @Column(columnDefinition = "timestamptz")
  private Instant orderCreatedAt;

  public CouponRedemption() {}

  public CouponRedemption(UUID reservationId, UUID couponId, UUID userId, Status status, BigDecimal discountAmount) {
    this.reservationId = reservationId;
    this.couponId = couponId;
    this.userId = userId;
    this.status = status;
    this.discountAmount = discountAmount;
  }

  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public UUID getCouponId() { return couponId; }
  public void setCouponId(UUID couponId) { this.couponId = couponId; }
  public UUID getUserId() { return userId; }
  public void setUserId(UUID userId) { this.userId = userId; }
  public UUID getReservationId() { return reservationId; }
  public Status getStatus() { return status; }
  public void setStatus(Status status) { this.status = status; }
  public BigDecimal getDiscountAmount() { return discountAmount; }
  public UUID getOrderId() { return orderId; }
  public void setOrderId(UUID orderId) { this.orderId = orderId; }
  public String getOrderCode() { return orderCode; }
  public void setOrderCode(String orderCode) { this.orderCode = orderCode; }
  public Instant getOrderCreatedAt() { return orderCreatedAt; }
  public void setOrderCreatedAt(Instant orderCreatedAt) { this.orderCreatedAt = orderCreatedAt; }

  /** reserved/confirmed = người dùng đang "đã dùng" mã này. */
  public boolean isActive() {
    return status == Status.reserved || status == Status.confirmed;
  }

  /** Mốc thời gian "đã dùng" để sắp xếp kho voucher. */
  public Instant usedAt() {
    return orderCreatedAt != null ? orderCreatedAt : createdAt;
  }
}
