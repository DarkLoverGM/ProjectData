package vn.shopnova.notification.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import vn.shopnova.notification.config.RabbitMQConfig;
import vn.shopnova.notification.messaging.dto.OrderEventMessage;
import vn.shopnova.notification.order.OrderNotificationService;
import vn.shopnova.notification.order.OrderNotificationService.InvalidEventException;

/**
 * Lab 04 phần D – Consumer: nhận sự kiện đơn hàng (JSON) từ {@code notification.order.queue}.
 *
 * <ul>
 *   <li>Dữ liệu sai → {@link AmqpRejectAndDontRequeueException} → message sang {@code notification.order.dlq}.
 *   <li>Lỗi tạm thời (order-service/Redis chết) → ném lỗi → Spring AMQP thử lại (retry) rồi mới sang DLQ.
 *   <li>Message trùng (cùng eventId) → bỏ qua, vẫn ACK.
 * </ul>
 */
@Component
public class OrderEventConsumer {

  private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);

  private final OrderNotificationService notifications;

  public OrderEventConsumer(OrderNotificationService notifications) {
    this.notifications = notifications;
  }

  @RabbitListener(queues = RabbitMQConfig.NOTIFICATION_ORDER_QUEUE)
  public void receive(OrderEventMessage event) {
    log.info("Consumer - Nhận sự kiện {} của đơn {} (thread {})",
        event == null ? null : event.eventType(), event == null ? null : event.orderCode(),
        Thread.currentThread().getName());
    try {
      notifications.handle(event);
    } catch (InvalidEventException e) {
      log.warn("Sự kiện không hợp lệ, chuyển sang DLQ: {} — {}", e.getMessage(), event);
      throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
    }
  }
}
