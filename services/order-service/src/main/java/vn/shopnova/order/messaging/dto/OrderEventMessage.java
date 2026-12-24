package vn.shopnova.order.messaging.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Lab 04 phần D: sự kiện đơn hàng gửi qua RabbitMQ ({@code shopnova.order.exchange}).
 * notification-service nhận bằng record cùng cấu trúc (JSON, không phụ thuộc tên class Java).
 *
 * @param eventId    UUID duy nhất — consumer dùng để chống xử lý trùng
 * @param eventType  = routing key: order.placed | order.status-changed | order.cancelled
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
    Instant occurredAt) {}
