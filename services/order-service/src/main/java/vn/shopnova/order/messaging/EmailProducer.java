package vn.shopnova.order.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import vn.shopnova.order.config.RabbitMQConfig;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;

/** Lab 04 phần B/C: gửi yêu cầu gửi Email lên RabbitMQ. */
@Component
public class EmailProducer {

  private static final Logger log = LoggerFactory.getLogger(EmailProducer.class);

  private final RabbitTemplate rabbitTemplate;

  public EmailProducer(RabbitTemplate rabbitTemplate) {
    this.rabbitTemplate = rabbitTemplate;
  }

  /** Phần B: message String qua Default Exchange (routing key = tên queue). */
  public void sendMessage(String message) {
    rabbitTemplate.convertAndSend(RabbitMQConfig.QUEUE_NAME, message);
    log.info("Producer - Đã gửi Message: {}", message);
  }

  /** Phần C: message JSON (record DTO) qua Direct Exchange + routing key. */
  public void sendJson(OrderEmailMessage message) {
    rabbitTemplate.convertAndSend(RabbitMQConfig.EMAIL_EXCHANGE, RabbitMQConfig.EMAIL_ROUTING_KEY, message);
    log.info("Producer - Đã gửi JSON Message: {}", message);
  }
}
