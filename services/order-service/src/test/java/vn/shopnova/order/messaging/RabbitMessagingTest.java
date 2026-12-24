package vn.shopnova.order.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.order.config.RabbitMQConfig;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;
import vn.shopnova.order.messaging.dto.OrderEventMessage;
import vn.shopnova.order.order.OrderEnums.OrderStatus;
import vn.shopnova.order.order.OrderEnums.PaymentStatus;
import vn.shopnova.order.order.OrderView;

/** Lab 04: Message Converter JSON + Producer (không cần RabbitMQ thật). */
class RabbitMessagingTest {

  private final MessageConverter converter = new RabbitMQConfig().jsonMessageConverter(JsonMapper.builder().build());

  /** Record phía consumer (khác package/tên class) — giống notification-service. */
  record ConsumerSideEvent(UUID eventId, String eventType, UUID orderId, String status, BigDecimal totalAmount,
      Instant occurredAt) {}

  @Test
  void recordDtoChuyenThanhJsonVaDocLaiDuocBangRecordKhac() throws Exception {
    OrderEventMessage sent = new OrderEventMessage(UUID.randomUUID(), "order.placed", UUID.randomUUID(),
        "ORD-20261224-ABCDE", UUID.randomUUID(), null, "pending", "unpaid", new BigDecimal("125000.50"),
        Instant.parse("2026-12-24T10:00:00Z"));

    Message msg = converter.toMessage(sent, new MessageProperties());
    assertEquals("application/json", msg.getMessageProperties().getContentType());
    String json = new String(msg.getBody(), StandardCharsets.UTF_8);
    assertTrue(json.contains("\"orderCode\":\"ORD-20261224-ABCDE\""), json);
    assertTrue(json.contains("\"occurredAt\":\"2026-12-24T10:00:00Z\""), json);

    // Consumer suy ra kiểu từ tham số của @RabbitListener (inferred type), không cần class của producer
    msg.getMessageProperties().setInferredArgumentType(ConsumerSideEvent.class);
    ConsumerSideEvent got = (ConsumerSideEvent) converter.fromMessage(msg);
    assertEquals(sent.eventId(), got.eventId());
    assertEquals(sent.orderId(), got.orderId());
    assertEquals("pending", got.status());
    assertEquals(0, new BigDecimal("125000.50").compareTo(got.totalAmount()));
    assertEquals(sent.occurredAt(), got.occurredAt());
  }

  @Test
  void emailProducerGuiDungExchangeVaRoutingKey() {
    RabbitTemplate template = mock(RabbitTemplate.class);
    EmailProducer producer = new EmailProducer(template);
    producer.sendMessage("hello");
    verify(template).convertAndSend(RabbitMQConfig.QUEUE_NAME, (Object) "hello");

    OrderEmailMessage body = new OrderEmailMessage("ORD-1", "An", "an@example.com", BigDecimal.TEN);
    producer.sendJson(body);
    verify(template).convertAndSend(RabbitMQConfig.EMAIL_EXCHANGE, RabbitMQConfig.EMAIL_ROUTING_KEY, (Object) body);
  }

  @Test
  void kiemTraMessageEmail() {
    assertTrue(new OrderEmailMessage("ORD-1", "An", "an@example.com", BigDecimal.TEN).isValid());
    assertFalse(new OrderEmailMessage("", "An", "an@example.com", BigDecimal.TEN).isValid());
    assertFalse(new OrderEmailMessage("ORD-1", "An", "khong-phai-email", BigDecimal.TEN).isValid());
    assertFalse(new OrderEmailMessage("ORD-1", "An", "an@example.com", BigDecimal.ZERO).isValid());
  }

  @Test
  void orderEventProducerDungRoutingKeyVaKhongNemLoiKhiBrokerChet() {
    RabbitTemplate template = mock(RabbitTemplate.class);
    OrderEventProducer producer = new OrderEventProducer(template);
    OrderView v = new OrderView();
    v.id = UUID.randomUUID();
    v.orderCode = "ORD-X";
    v.userId = UUID.randomUUID();
    v.status = OrderStatus.confirmed;
    v.paymentStatus = PaymentStatus.paid;
    v.totalAmount = BigDecimal.ONE;

    OrderEventMessage m = OrderEventProducer.toMessage(RabbitMQConfig.RK_ORDER_STATUS_CHANGED, v);
    assertNotNull(m.eventId());
    assertEquals("confirmed", m.status());
    assertEquals("paid", m.paymentStatus());
    assertEquals(v.userId, m.userId());

    producer.statusChanged(v); // gọi trực tiếp (không qua proxy @Async)
    verify(template).convertAndSend(eq(RabbitMQConfig.ORDER_EXCHANGE), eq(RabbitMQConfig.RK_ORDER_STATUS_CHANGED),
        any(OrderEventMessage.class));

    doThrow(new AmqpConnectException(new java.net.ConnectException("down")))
        .when(template).convertAndSend(anyString(), anyString(), any(Object.class));
    producer.orderCancelled(v); // chỉ log, không ném lỗi ra luồng nghiệp vụ
  }
}
