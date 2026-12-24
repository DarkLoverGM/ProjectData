package vn.shopnova.notification.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.notification.config.RabbitMQConfig;
import vn.shopnova.notification.inbox.NotificationStore;
import vn.shopnova.notification.messaging.OrderEventConsumer;
import vn.shopnova.notification.messaging.dto.OrderEventMessage;
import vn.shopnova.notification.socket.RealtimeGateway;

class OrderNotificationServiceTest {

  private final JsonMapper json = JsonMapper.builder().build();
  private OrderClient orders;
  private NotificationStore store;
  private RealtimeGateway gateway;
  private OrderNotificationService service;
  private final UUID orderId = UUID.randomUUID();
  private final UUID userId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    orders = mock(OrderClient.class);
    store = mock(NotificationStore.class);
    gateway = mock(RealtimeGateway.class);
    service = new OrderNotificationService(orders, store, gateway);
    when(store.markProcessing(anyString())).thenReturn(true);
  }

  private OrderEventMessage event(String type, String status, UUID user) {
    return new OrderEventMessage(UUID.randomUUID(), type, orderId, "ORD-20261224-AAAAA", user, null, status,
        "unpaid", new BigDecimal("150000"), Instant.parse("2026-12-24T10:00:00Z"));
  }

  private JsonNode order(String status, UUID owner) {
    return json.readTree("{\"id\":\"" + orderId + "\",\"orderCode\":\"ORD-20261224-AAAAA\",\"userId\":\"" + owner
        + "\",\"status\":\"" + status + "\",\"paymentStatus\":\"paid\",\"totalAmount\":150000}");
  }

  @Test
  void suKienHopLe_luuThongBaoVaDayRealtime() {
    when(orders.getOrder(orderId)).thenReturn(order("confirmed", userId));
    assertEquals(OrderNotificationService.Result.PROCESSED,
        service.handle(event("order.status-changed", "confirmed", userId)));
    verify(store).add(eq(userId.toString()), anyMap());
    verify(gateway).emit(eq("user:" + userId), eq(OrderNotificationService.SOCKET_EVENT), any());
  }

  @Test
  void noiDungThongBaoDatHang() {
    Map<String, Object> n = OrderNotificationService.build(event("order.placed", "pending", userId),
        order("pending", userId));
    assertEquals("Đặt hàng thành công", n.get("title"));
    assertTrue(n.get("message").toString().contains("150.000đ"), n.get("message").toString());
    assertEquals("paid", n.get("paymentStatus"));
  }

  @Test
  void suKienTrung_boQua() {
    when(store.markProcessing(anyString())).thenReturn(false);
    assertEquals(OrderNotificationService.Result.DUPLICATE,
        service.handle(event("order.placed", "pending", userId)));
    verify(orders, never()).getOrder(any());
  }

  @Test
  void duLieuKhongHopLe_khongGoiOrderService() {
    assertThrows(OrderNotificationService.InvalidEventException.class,
        () -> service.handle(event("order.unknown", "flying", null)));
    assertEquals(3, OrderNotificationService.validate(event("order.unknown", "flying", null)).size());
    verify(orders, never()).getOrder(any());
  }

  @Test
  void donKhongTonTaiHoacSaiChuDon_khongHopLe() {
    when(orders.getOrder(orderId)).thenThrow(ApiException.notFound("x"));
    assertThrows(OrderNotificationService.InvalidEventException.class,
        () -> service.handle(event("order.placed", "pending", userId)));

    doReturn(order("pending", UUID.randomUUID())).when(orders).getOrder(orderId);
    assertThrows(OrderNotificationService.InvalidEventException.class,
        () -> service.handle(event("order.placed", "pending", userId)));
    verify(store, never()).add(anyString(), anyMap());
  }

  @Test
  void orderServiceTamLoi_nemLoiDeThuLaiVaBoDanhDau() {
    when(orders.getOrder(orderId)).thenThrow(ApiException.serviceUnavailable("down"));
    OrderEventMessage e = event("order.placed", "pending", userId);
    assertThrows(ApiException.class, () -> service.handle(e));
    verify(store).unmark(e.eventId().toString());
  }

  @Test
  void consumerChuyenLoiDuLieuThanhRejectKhongRequeue() {
    OrderEventConsumer consumer = new OrderEventConsumer(service);
    assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumer.receive(null));
  }

  @Test
  void jsonCuaOrderServiceDocDuocVaoRecord() {
    MessageConverter converter = new RabbitMQConfig().jsonMessageConverter(json);
    String body = "{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventType\":\"order.cancelled\",\"orderId\":\""
        + orderId + "\",\"orderCode\":\"ORD-1\",\"userId\":\"" + userId + "\",\"shopId\":null,"
        + "\"status\":\"cancelled\",\"paymentStatus\":\"unpaid\",\"totalAmount\":99000.5,"
        + "\"occurredAt\":\"2026-12-24T10:00:00Z\",\"extraField\":1}";
    MessageProperties props = new MessageProperties();
    props.setContentType("application/json");
    props.setHeader("__TypeId__", "vn.shopnova.order.messaging.dto.OrderEventMessage"); // class bên producer
    props.setInferredArgumentType(OrderEventMessage.class);
    OrderEventMessage got = (OrderEventMessage) converter.fromMessage(
        new Message(body.getBytes(StandardCharsets.UTF_8), props));
    assertEquals(orderId, got.orderId());
    assertEquals("cancelled", got.status());
    assertEquals(0, new BigDecimal("99000.5").compareTo(got.totalAmount()));
    assertTrue(OrderNotificationService.validate(got).isEmpty());
  }
}
