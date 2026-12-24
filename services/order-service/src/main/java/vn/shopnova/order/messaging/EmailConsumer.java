package vn.shopnova.order.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import vn.shopnova.order.config.RabbitMQConfig;
import vn.shopnova.order.demo.EmailService;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;

/**
 * Lab 04 phần B/C: lắng nghe queue Email. Listener chạy trên luồng riêng của container
 * (độc lập với Request Thread) nên EmailService không cần @Async.
 */
@Component
public class EmailConsumer {

  private static final Logger log = LoggerFactory.getLogger(EmailConsumer.class);

  private final EmailService emailService;

  public EmailConsumer(EmailService emailService) {
    this.emailService = emailService;
  }

  @RabbitListener(queues = RabbitMQConfig.QUEUE_NAME)
  public void receiveMessage(String message) throws InterruptedException {
    log.info("Consumer - Nhận Message: {}", message);
    log.info("Consumer Thread: {}", Thread.currentThread().getName());
    emailService.sendEmail(message);
  }

  @RabbitListener(queues = RabbitMQConfig.EMAIL_JSON_QUEUE)
  public void receiveJson(OrderEmailMessage message) throws InterruptedException {
    log.info("Consumer - Nhận JSON Message: {}", message);
    if (message == null || !message.isValid()) {
      // Dữ liệu sai: không xử lý lại (không requeue) để tránh lặp vô hạn
      throw new AmqpRejectAndDontRequeueException("Message Email không hợp lệ: " + message);
    }
    emailService.sendEmail("Xác nhận đơn " + message.orderCode() + " (" + message.totalAmount()
        + "đ) tới " + message.customerName() + " <" + message.email() + ">");
  }
}
