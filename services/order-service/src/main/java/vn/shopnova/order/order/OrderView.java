package vn.shopnova.order.order;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import vn.shopnova.order.order.OrderEnums.EscrowStatus;
import vn.shopnova.order.order.OrderEnums.OrderStatus;
import vn.shopnova.order.order.OrderEnums.PaymentMethod;
import vn.shopnova.order.order.OrderEnums.PaymentStatus;

/**
 * JSON public của một đơn hàng — cùng field với entity TypeORM. Quan hệ (customer, coupon,
 * orderDetails) chỉ xuất hiện khi được "load" như bản NestJS: field Java = null → bỏ khỏi JSON;
 * Optional.empty() → {@code null} (quan hệ đã load nhưng không có giá trị, vd đơn không dùng mã).
 */
@JsonPropertyOrder({
  "id", "createdAt", "updatedAt", "orderCode", "customerId", "customer", "userId", "couponId", "coupon",
  "shipperId", "deliveryProofUrl", "deliveredAt", "paymentTransactionId", "paidAt", "status",
  "paymentMethod", "paymentStatus", "subtotal", "discountAmount", "shippingFee", "totalAmount",
  "shippingName", "shippingPhone", "shippingAddress", "note", "shopId", "escrowStatus", "platformFee",
  "idempotencyKey", "orderDetails"
})
public class OrderView {
  public UUID id;
  public Instant createdAt;
  public Instant updatedAt;
  public String orderCode;
  public UUID customerId;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public Optional<JsonNode> customer;

  public UUID userId;
  public UUID couponId;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public Optional<JsonNode> coupon;

  public UUID shipperId;
  public String deliveryProofUrl;
  public Instant deliveredAt;
  public String paymentTransactionId;
  public Instant paidAt;
  public OrderStatus status;
  public PaymentMethod paymentMethod;
  public PaymentStatus paymentStatus;
  public BigDecimal subtotal;
  public BigDecimal discountAmount;
  public BigDecimal shippingFee;
  public BigDecimal totalAmount;
  public String shippingName;
  public String shippingPhone;
  public String shippingAddress;
  public String note;
  public UUID shopId;
  public EscrowStatus escrowStatus;
  public BigDecimal platformFee;
  public String idempotencyKey;

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public List<OrderDetail> orderDetails;

  public static OrderView of(OrderEntity o) {
    OrderView v = new OrderView();
    v.id = o.getId();
    v.createdAt = o.getCreatedAt();
    v.updatedAt = o.getUpdatedAt();
    v.orderCode = o.getOrderCode();
    v.customerId = o.getCustomerId();
    v.userId = o.getUserId();
    v.couponId = o.getCouponId();
    v.shipperId = o.getShipperId();
    v.deliveryProofUrl = o.getDeliveryProofUrl();
    v.deliveredAt = o.getDeliveredAt();
    v.paymentTransactionId = o.getPaymentTransactionId();
    v.paidAt = o.getPaidAt();
    v.status = o.getStatus();
    v.paymentMethod = o.getPaymentMethod();
    v.paymentStatus = o.getPaymentStatus();
    v.subtotal = o.getSubtotal();
    v.discountAmount = o.getDiscountAmount();
    v.shippingFee = o.getShippingFee();
    v.totalAmount = o.getTotalAmount();
    v.shippingName = o.getShippingName();
    v.shippingPhone = o.getShippingPhone();
    v.shippingAddress = o.getShippingAddress();
    v.note = o.getNote();
    v.shopId = o.getShopId();
    v.escrowStatus = o.getEscrowStatus();
    v.platformFee = o.getPlatformFee();
    v.idempotencyKey = o.getIdempotencyKey();
    return v;
  }
}
