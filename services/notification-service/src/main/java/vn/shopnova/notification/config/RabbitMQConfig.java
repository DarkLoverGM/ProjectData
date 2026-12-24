package vn.shopnova.notification.config;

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
 * Lab 04 phần D – phía Consumer. Khai báo giống hệt order-service (cùng tên, cùng tham số) để bên nào
 * khởi động trước cũng tạo được Exchange/Queue/Binding (docs/CONTRACTS.md §RabbitMQ).
 *
 * <pre>
 * order-service ──(routing key order.placed | order.status-changed | order.cancelled)──▶
 *   shopnova.order.exchange (topic) ──binding "order.#"──▶ notification.order.queue ──▶ OrderEventConsumer
 *   message lỗi (dữ liệu sai / hết lượt thử lại) ──▶ shopnova.order.dlx ──▶ notification.order.dlq
 * </pre>
 */
@Configuration
public class RabbitMQConfig {

  public static final String ORDER_EXCHANGE = "shopnova.order.exchange";
  public static final String ORDER_DLX = "shopnova.order.dlx";
  public static final String NOTIFICATION_ORDER_QUEUE = "notification.order.queue";
  public static final String NOTIFICATION_ORDER_DLQ = "notification.order.dlq";
  public static final String NOTIFICATION_ORDER_BINDING = "order.#";
  public static final String NOTIFICATION_ORDER_DEAD_KEY = "notification.order.dead";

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

  /** JSON ↔ record (Jackson 3). Kiểu đích suy ra từ tham số của @RabbitListener. */
  @Bean
  public MessageConverter jsonMessageConverter(JsonMapper jsonMapper) {
    return new JacksonJsonMessageConverter(jsonMapper);
  }
}
