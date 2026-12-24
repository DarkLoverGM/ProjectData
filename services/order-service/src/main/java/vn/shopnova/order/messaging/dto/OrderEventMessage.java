package vn.shopnova.order.messaging.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import vn.shopnova.order.order.OrderView;

/**
 * Lab 04 phần D: payload sự kiện {@code order.status-changed} (Redis Stream {@code shopnova:events},
 * phát qua outbox). notification-service đọc bằng record cùng cấu trúc JSON.
 *
 * @param eventId    UUID duy nhất — consumer dùng để chống xử lý trùng
 * @param eventType  order.status-changed (endpoint demo có thể gửi giá trị khác để kiểm thử dữ liệu sai)
 */
public record OrderEventMessage(
    UUID eventId,
    String eventType,
    UUID orderId,
    String orderCode,
    UUID userId,
    UUID shopId,
    String status,
    String paymentStatus,
    BigDecimal totalAmount,
    Instant occurredAt) {

  public static final String STATUS_CHANGED = "order.status-changed";

  /** Dựng sự kiện từ đơn hàng hiện tại. */
  public static OrderEventMessage of(String eventType, OrderView o) {
    return new OrderEventMessage(UUID.randomUUID(), eventType, o.id, o.orderCode, o.userId, o.shopId,
        o.status == null ? null : o.status.name(),
        o.paymentStatus == null ? null : o.paymentStatus.name(),
        o.totalAmount, Instant.now());
  }
}
