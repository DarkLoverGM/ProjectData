package vn.shopnova.notification.messaging.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Sự kiện đơn hàng nhận từ RabbitMQ — cùng cấu trúc JSON với record của order-service. */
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
