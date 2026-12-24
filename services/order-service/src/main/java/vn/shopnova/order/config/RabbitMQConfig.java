package vn.shopnova.order.config;

import java.util.Map;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lab 04 – cấu hình RabbitMQ của order-service (docs/CONTRACTS.md §RabbitMQ).
 *
 * <ul>
 *   <li>Phần B: {@code email.queue} dùng Default Exchange (routing key = tên queue), message String.
 *   <li>Phần C: Direct Exchange {@code shopnova.email.exchange} → {@code email.json.queue}, routing key
 *       {@code email.order-confirmation}, message JSON (record DTO).
 *   <li>Phần D: Topic Exchange {@code shopnova.order.exchange} → {@code notification.order.queue}
 *       (binding {@code order.#}) do notification-service tiêu thụ; message lỗi sang DLX/DLQ.
 * </ul>
 *
 * <p>Queue nghiệp vụ được khai báo ở CẢ producer lẫn consumer (cùng tham số) để message không bị mất
 * khi notification-service chưa khởi động lần nào. RabbitAdmin chỉ khai báo khi kết nối được broker.
 */
@Configuration
public class RabbitMQConfig {

  // ---------- Phần B: String message, Default Exchange ----------
  public static final String QUEUE_NAME = "email.queue";

  // ---------- Phần C: JSON message, Direct Exchange ----------
  public static final String EMAIL_EXCHANGE = "shopnova.email.exchange";
  public static final String EMAIL_JSON_QUEUE = "email.json.queue";
  public static final String EMAIL_ROUTING_KEY = "email.order-confirmation";

  // ---------- Phần D: sự kiện đơn hàng giữa các microservice ----------
  public static final String ORDER_EXCHANGE = "shopnova.order.exchange";
  public static final String ORDER_DLX = "shopnova.order.dlx";
  public static final String NOTIFICATION_ORDER_QUEUE = "notification.order.queue";
  public static final String NOTIFICATION_ORDER_DLQ = "notification.order.dlq";
  public static final String NOTIFICATION_ORDER_BINDING = "order.#";
  public static final String NOTIFICATION_ORDER_DEAD_KEY = "notification.order.dead";
  public static final String RK_ORDER_PLACED = "order.placed";
  public static final String RK_ORDER_STATUS_CHANGED = "order.status-changed";
  public static final String RK_ORDER_CANCELLED = "order.cancelled";

  @Bean
  public Queue emailQueue() {
    return new Queue(QUEUE_NAME, true);
  }

  @Bean
  public DirectExchange emailExchange() {
    return new DirectExchange(EMAIL_EXCHANGE, true, false);
  }

  @Bean
  public Queue emailJsonQueue() {
    return new Queue(EMAIL_JSON_QUEUE, true);
  }

  @Bean
  public Binding emailJsonBinding() {
    return BindingBuilder.bind(emailJsonQueue()).to(emailExchange()).with(EMAIL_ROUTING_KEY);
  }

  @Bean
  public TopicExchange orderExchange() {
    return new TopicExchange(ORDER_EXCHANGE, true, false);
  }

  @Bean
  public DirectExchange orderDeadLetterExchange() {
    return new DirectExchange(ORDER_DLX, true, false);
  }

  @Bean
  public Queue notificationOrderQueue() {
    return QueueBuilder.durable(NOTIFICATION_ORDER_QUEUE)
        .withArguments(Map.of(
            "x-dead-letter-exchange", ORDER_DLX,
            "x-dead-letter-routing-key", NOTIFICATION_ORDER_DEAD_KEY))
        .build();
  }

  @Bean
  public Queue notificationOrderDeadLetterQueue() {
    return QueueBuilder.durable(NOTIFICATION_ORDER_DLQ).build();
  }

  @Bean
  public Binding notificationOrderBinding() {
    return BindingBuilder.bind(notificationOrderQueue()).to(orderExchange()).with(NOTIFICATION_ORDER_BINDING);
  }

  @Bean
  public Binding notificationOrderDeadLetterBinding() {
    return BindingBuilder.bind(notificationOrderDeadLetterQueue()).to(orderDeadLetterExchange())
        .with(NOTIFICATION_ORDER_DEAD_KEY);
  }

  /**
   * Message Converter Java ↔ JSON (Jackson 3, thay cho Jackson2JsonMessageConverter đã deprecated).
   * Spring Boot tự gắn bean này vào RabbitTemplate và listener container.
   */
  @Bean
  public MessageConverter jsonMessageConverter(JsonMapper jsonMapper) {
    return new JacksonJsonMessageConverter(jsonMapper);
  }
}
