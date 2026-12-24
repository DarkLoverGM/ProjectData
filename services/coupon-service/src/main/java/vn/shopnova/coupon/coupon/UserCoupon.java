package vn.shopnova.coupon.coupon;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Kho voucher: mã giảm giá người dùng đã lưu. Trạng thái "đã dùng" không lưu ở đây mà lấy từ
 * bảng coupon_redemption (status reserved/confirmed). userId là UUID bên auth-service (không có FK thật).
 */
@Entity
@Table(
    name = "user_coupon",
    uniqueConstraints = @UniqueConstraint(name = "uq_user_coupon", columnNames = {"userId", "couponId"}),
    indexes = @Index(name = "idx_user_coupon_coupon", columnList = "couponId"))
public class UserCoupon {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  private Instant updatedAt;

  @Column(nullable = false)
  private UUID userId;

  @Column(nullable = false)
  private UUID couponId;

  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public UUID getUserId() { return userId; }
  public UUID getCouponId() { return couponId; }
}
