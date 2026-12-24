package vn.shopnova.order.order;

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
import vn.shopnova.order.order.OrderEnums.EscrowStatus;
import vn.shopnova.order.order.OrderEnums.OrderStatus;
import vn.shopnova.order.order.OrderEnums.PaymentMethod;
import vn.shopnova.order.order.OrderEnums.PaymentStatus;

/**
 * Đơn hàng (bảng {@code orders} — "order" là từ khóa SQL). customerId / userId / shipperId / shopId
 * là UUID của service khác (không có FK thật). Không khai báo quan hệ JPA: order_detail và coupon
 * được nạp theo lô ở {@link OrderAssembler} để tránh N+1 và lazy proxy khi serialize.
 */
@Entity(name = "OrderEntity")
@Table(
    name = "orders",
    indexes = {
      @Index(name = "idx_orders_code", columnList = "orderCode", unique = true),
      @Index(name = "idx_orders_customer_created", columnList = "customerId, createdAt"),
      @Index(name = "idx_orders_user", columnList = "userId"),
      @Index(name = "idx_orders_shipper", columnList = "shipperId"),
      @Index(name = "idx_orders_shop", columnList = "shopId"),
      @Index(name = "idx_orders_idempotency", columnList = "idempotencyKey"),
      @Index(name = "idx_orders_status_updated", columnList = "status, updatedAt")
    })
public class OrderEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  private Instant updatedAt;

  @Column(length = 40, nullable = false)
  private String orderCode;

  @Column(nullable = false)
  private UUID customerId;

  private UUID userId;
  private UUID couponId;
  private UUID shipperId;

  @Column(columnDefinition = "varchar")
  private String deliveryProofUrl;

  @Column(columnDefinition = "timestamptz")
  private Instant deliveredAt;

  @Column(length = 120)
  private String paymentTransactionId;

  @Column(columnDefinition = "timestamptz")
  private Instant paidAt;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, nullable = false)
  private OrderStatus status = OrderStatus.pending;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, nullable = false)
  private PaymentMethod paymentMethod = PaymentMethod.cod;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, nullable = false)
  private PaymentStatus paymentStatus = PaymentStatus.unpaid;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal subtotal = BigDecimal.ZERO;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal discountAmount = BigDecimal.ZERO;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal shippingFee = BigDecimal.ZERO;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal totalAmount = BigDecimal.ZERO;

  @Column(length = 120, nullable = false)
  private String shippingName;

  @Column(length = 20, nullable = false)
  private String shippingPhone;

  @Column(length = 300, nullable = false)
  private String shippingAddress;

  @Column(columnDefinition = "text")
  private String note;

  private UUID shopId;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, nullable = false)
  private EscrowStatus escrowStatus = EscrowStatus.holding;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal platformFee = BigDecimal.ZERO;

  @Column(length = 100)
  private String idempotencyKey;

  /**
   * Mã saga đặt hàng (chung cho mọi đơn tách của 1 lần đặt): khóa giữ lượt mã giảm giá ở coupon-service và
   * đặt chỗ tồn kho ở product-service. Không có trong JSON public; gửi kèm order.cancelled.
   */
  private UUID reservationId;

  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public String getOrderCode() { return orderCode; }
  public void setOrderCode(String orderCode) { this.orderCode = orderCode; }
  public UUID getCustomerId() { return customerId; }
  public void setCustomerId(UUID customerId) { this.customerId = customerId; }
  public UUID getUserId() { return userId; }
  public void setUserId(UUID userId) { this.userId = userId; }
  public UUID getCouponId() { return couponId; }
  public void setCouponId(UUID couponId) { this.couponId = couponId; }
  public UUID getShipperId() { return shipperId; }
  public void setShipperId(UUID shipperId) { this.shipperId = shipperId; }
  public String getDeliveryProofUrl() { return deliveryProofUrl; }
  public void setDeliveryProofUrl(String deliveryProofUrl) { this.deliveryProofUrl = deliveryProofUrl; }
  public Instant getDeliveredAt() { return deliveredAt; }
  public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
  public String getPaymentTransactionId() { return paymentTransactionId; }
  public void setPaymentTransactionId(String v) { this.paymentTransactionId = v; }
  public Instant getPaidAt() { return paidAt; }
  public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }
  public OrderStatus getStatus() { return status; }
  public void setStatus(OrderStatus status) { this.status = status; }
  public PaymentMethod getPaymentMethod() { return paymentMethod; }
  public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
  public PaymentStatus getPaymentStatus() { return paymentStatus; }
  public void setPaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
  public BigDecimal getSubtotal() { return subtotal; }
  public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
  public BigDecimal getDiscountAmount() { return discountAmount; }
  public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }
  public BigDecimal getShippingFee() { return shippingFee; }
  public void setShippingFee(BigDecimal shippingFee) { this.shippingFee = shippingFee; }
  public BigDecimal getTotalAmount() { return totalAmount; }
  public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
  public String getShippingName() { return shippingName; }
  public void setShippingName(String shippingName) { this.shippingName = shippingName; }
  public String getShippingPhone() { return shippingPhone; }
  public void setShippingPhone(String shippingPhone) { this.shippingPhone = shippingPhone; }
  public String getShippingAddress() { return shippingAddress; }
  public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }
  public String getNote() { return note; }
  public void setNote(String note) { this.note = note; }
  public UUID getShopId() { return shopId; }
  public void setShopId(UUID shopId) { this.shopId = shopId; }
  public EscrowStatus getEscrowStatus() { return escrowStatus; }
  public void setEscrowStatus(EscrowStatus escrowStatus) { this.escrowStatus = escrowStatus; }
  public BigDecimal getPlatformFee() { return platformFee; }
  public void setPlatformFee(BigDecimal platformFee) { this.platformFee = platformFee; }
  public String getIdempotencyKey() { return idempotencyKey; }
  public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
  public UUID getReservationId() { return reservationId; }
  public void setReservationId(UUID reservationId) { this.reservationId = reservationId; }
}
