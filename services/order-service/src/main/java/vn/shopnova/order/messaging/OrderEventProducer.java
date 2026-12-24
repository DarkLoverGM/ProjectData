package vn.shopnova.order.messaging;

import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import vn.shopnova.order.config.RabbitMQConfig;
import vn.shopnova.order.messaging.dto.OrderEventMessage;
import vn.shopnova.order.order.OrderView;

/**
 * Lab 04 phần D: phát sự kiện đơn hàng (JSON) lên Topic Exchange {@code shopnova.order.exchange};
 * notification-service tiêu thụ để tạo thông báo cho khách.
 *
 * <p>Gọi SAU khi transaction cục bộ đã commit. {@link Async}: request đặt hàng / đổi trạng thái không
 * phải chờ broker; broker lỗi chỉ ghi log (luồng nghiệp vụ chính + Redis Streams outbox vẫn chạy).
 */
@Component
public class OrderEventProducer {

  private static final Logger log = LoggerFactory.getLogger(OrderEventProducer.class);

  private final RabbitTemplate rabbitTemplate;

  public OrderEventProducer(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  @Async
  public void orderPlaced(OrderView order) {
    publish(RabbitMQConfig.RK_ORDER_PLACED, order);
  }

  @Async
  public void statusChanged(OrderView order) {
    publish(RabbitMQConfig.RK_ORDER_STATUS_CHANGED, order);
  }

  @Async
  public void orderCancelled(OrderView order) {
    publish(RabbitMQConfig.RK_ORDER_CANCELLED, order);
  }

  /** Dựng message từ đơn hàng (static để kiểm thử). */
  public static OrderEventMessage toMessage(String eventType, OrderView o) {
    return new OrderEventMessage(UUID.randomUUID(), eventType, o.id, o.orderCode, o.userId, o.shopId,
        o.status == null ? null : o.status.name(),
        o.paymentStatus == null ? null : o.paymentStatus.name(),
        o.totalAmount, Instant.now());
  }

  /** Gửi nguyên message (endpoint demo kiểm thử dữ liệu hợp lệ / không hợp lệ). Lỗi broker ném ra. */
  public void sendRaw(String routingKey, OrderEventMessage message) {
    rabbitTemplate.convertAndSend(RabbitMQConfig.ORDER_EXCHANGE, routingKey, message);
    log.info("Producer - Đã gửi sự kiện {} : {}", routingKey, message);
  }

  private void publish(String routingKey, OrderView order) {
    if (order == null || order.id == null) return;
    try {
      sendRaw(routingKey, toMessage(routingKey, order));
    } catch (AmqpException e) {
      log.warn("Không gửi được sự kiện {} của đơn {} lên RabbitMQ: {}", routingKey, order.orderCode, e.getMessage());
    }
  }
}
