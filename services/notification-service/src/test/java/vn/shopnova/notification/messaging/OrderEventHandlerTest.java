package vn.shopnova.notification.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.NonRetryableEventException;
import vn.shopnova.notification.messaging.dto.OrderEventMessage;
import vn.shopnova.notification.order.OrderNotificationService;

/** Lab 04 phần D trên Redis Streams: sự kiện miền order.* → message thông báo (không cần Redis thật). */
class OrderEventHandlerTest {

  private final JsonMapper json = JsonMapper.builder().build();
  private final OrderNotificationService notifications = mock(OrderNotificationService.class);
  private final OrderEventHandler handler = new OrderEventHandler(notifications, json);
  private final UUID userId = UUID.randomUUID();
  private final Instant at = Instant.parse("2026-12-24T10:00:00Z");

  private DomainEvent event(String type, String payload) {
    return new DomainEvent(UUID.randomUUID().toString(), type, "order-service", at, json.readTree(payload));
  }

  @Test
  void ngheDungBaLoaiSuKienDonHang() {
    assertEquals(java.util.Set.of("order.placed", "order.cancelled", "order.status-changed"), handler.eventTypes());
  }

  @Test
  void orderPlacedTachMoiDonConMotThongBaoVaEventIdOnDinh() {
    UUID o1 = UUID.randomUUID();
    UUID o2 = UUID.randomUUID();
    DomainEvent e = event("order.placed", "{\"userId\":\"" + userId + "\",\"orderIds\":[\"" + o1 + "\",\"" + o2
        + "\"],\"orders\":[{\"id\":\"" + o1 + "\",\"orderCode\":\"ORD-A\"},{\"id\":\"" + o2
        + "\",\"orderCode\":\"ORD-B\"}],\"totalAmount\":300000}");
    List<OrderEventMessage> m = OrderEventHandler.toMessages(e, json);
    assertEquals(2, m.size());
    assertEquals(o1, m.get(0).orderId());
    assertEquals("ORD-B", m.get(1).orderCode());
    assertEquals("pending", m.get(0).status());
    assertEquals(userId, m.get(1).userId());
    assertEquals(at, m.get(0).occurredAt());
    assertNotEquals(m.get(0).eventId(), m.get(1).eventId());
    // Giao lại cùng sự kiện → cùng eventId → OrderNotificationService chống trùng được
    assertEquals(m.get(0).eventId(), OrderEventHandler.toMessages(e, json).get(0).eventId());
    m.forEach(x -> assertTrue(OrderNotificationService.validate(x).isEmpty(), x.toString()));

    handler.handle(e);
    verify(notifications, times(2)).handle(any());
  }

  @Test
  void orderCancelledThanhTrangThaiCancelled() {
    UUID orderId = UUID.randomUUID();
    DomainEvent e = event("order.cancelled", "{\"orderId\":\"" + orderId + "\",\"userId\":\"" + userId
        + "\",\"couponId\":null,\"reservationId\":null,\"items\":[]}");
    OrderEventMessage m = OrderEventHandler.toMessages(e, json).getFirst();
    assertEquals(UUID.fromString(e.id()), m.eventId());
    assertEquals("order.cancelled", m.eventType());
    assertEquals("cancelled", m.status());
    assertEquals(orderId, m.orderId());
    assertTrue(OrderNotificationService.validate(m).isEmpty());
  }

  @Test
  void orderStatusChangedPayloadLaOrderEventMessage() {
    UUID eventId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    DomainEvent e = event("order.status-changed", "{\"eventId\":\"" + eventId
        + "\",\"eventType\":\"order.status-changed\",\"orderId\":\"" + orderId + "\",\"orderCode\":\"ORD-1\","
        + "\"userId\":\"" + userId + "\",\"status\":\"shipping\",\"paymentStatus\":\"unpaid\","
        + "\"totalAmount\":150000,\"occurredAt\":\"2026-12-24T11:00:00Z\",\"extra\":true}");
    OrderEventMessage m = OrderEventHandler.toMessages(e, json).getFirst();
    assertEquals(eventId, m.eventId());
    assertEquals("shipping", m.status());
    assertEquals(Instant.parse("2026-12-24T11:00:00Z"), m.occurredAt());

    handler.handle(e);
    ArgumentCaptor<OrderEventMessage> sent = ArgumentCaptor.forClass(OrderEventMessage.class);
    verify(notifications).handle(sent.capture());
    assertEquals(orderId, sent.getValue().orderId());
  }

  @Test
  void payloadSaiDinhDangLaNonRetryable() {
    assertThrows(NonRetryableEventException.class,
        () -> OrderEventHandler.toMessages(event("order.placed", "{\"userId\":\"" + userId + "\"}"), json));
    assertThrows(NonRetryableEventException.class,
        () -> OrderEventHandler.toMessages(event("order.cancelled", "{\"orderId\":\"khong-phai-uuid\"}"), json));
    assertThrows(NonRetryableEventException.class,
        () -> OrderEventHandler.toMessages(event("order.status-changed", "{\"orderId\":123,\"eventId\":\"x\"}"), json));
    assertThrows(NonRetryableEventException.class,
        () -> OrderEventHandler.toMessages(event("order.status-changed", "[1,2]"), json));
  }

  @Test
  void loiDuLieuVaLoiTamThoiTuServiceDuocNemRa() {
    DomainEvent e = event("order.cancelled", "{\"orderId\":\"" + UUID.randomUUID() + "\",\"userId\":\"" + userId + "\"}");
    doThrow(new OrderNotificationService.InvalidEventException("sai chủ đơn")).when(notifications).handle(any());
    assertThrows(NonRetryableEventException.class, () -> handler.handle(e));

    doThrow(ApiException.serviceUnavailable("order-service down")).when(notifications).handle(any());
    assertThrows(ApiException.class, () -> handler.handle(e)); // không phải NonRetryable → thử lại
  }
}
