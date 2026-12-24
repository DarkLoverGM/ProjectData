package vn.shopnova.notification.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.notification.messaging.dto.OrderEventMessage;
import vn.shopnova.notification.order.OrderNotificationService;
import vn.shopnova.notification.order.OrderNotificationService.InvalidEventException;

/**
 * Lab 04 phần D – Consumer (Redis Streams thay RabbitMQ): nghe sự kiện đơn hàng trên stream
 * {@code shopnova:events} bằng consumer group {@code notification-service} (StreamEventConsumer của
 * common-messaging), chuẩn hóa thành {@link OrderEventMessage} rồi giao cho {@link OrderNotificationService}.
 *
 * <ul>
 *   <li>{@code order.placed}: mỗi đơn con trong {@code orders[]} một thông báo (eventId suy ra từ id sự kiện + orderId).
 *   <li>{@code order.cancelled}: {@code {orderId, userId}} → trạng thái {@code cancelled}.
 *   <li>{@code order.status-changed}: payload chính là {@code OrderEventMessage}.
 *   <li>Dữ liệu sai → {@link InvalidEventException} (NonRetryable) → chuyển ngay sang {@code shopnova:events:dead}.
 *   <li>Lỗi tạm thời (order-service/Redis) → ném lỗi, sự kiện nằm pending và được thử lại (tối đa 10 lần rồi sang dead).
 *   <li>Trùng (cùng eventId) → bỏ qua.
 * </ul>
 */
@Component
public class OrderEventHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(OrderEventHandler.class);

  public static final String PLACED = "order.placed";
  public static final String CANCELLED = "order.cancelled";
  public static final String STATUS_CHANGED = "order.status-changed";

  private final OrderNotificationService notifications;
  private final ObjectMapper mapper;

  public OrderEventHandler(OrderNotificationService notifications, ObjectMapper mapper) {
    this.notifications = notifications;
    this.mapper = mapper;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(PLACED, CANCELLED, STATUS_CHANGED);
  }

  @Override
  public void handle(DomainEvent event) {
    List<OrderEventMessage> messages = toMessages(event, mapper);
    for (OrderEventMessage m : messages) {
      log.info("Consumer - Nhận sự kiện {} của đơn {} (stream id {}, thread {})",
          m.eventType(), m.orderCode() == null ? m.orderId() : m.orderCode(), event.id(),
          Thread.currentThread().getName());
      notifications.handle(m);
    }
  }

  /** Chuyển sự kiện miền thành các message thông báo (static để kiểm thử). Payload sai → InvalidEventException. */
  static List<OrderEventMessage> toMessages(DomainEvent event, ObjectMapper mapper) {
    JsonNode p = event.payload();
    if (p == null || !p.isObject()) throw new InvalidEventException("payload không phải JSON object");
    Instant at = event.occurredAt();
    try {
      return switch (event.type()) {
        case STATUS_CHANGED -> List.of(mapper.treeToValue(p, OrderEventMessage.class));
        case CANCELLED -> List.of(new OrderEventMessage(uuid(event.id()), CANCELLED, uuid(text(p, "orderId")),
            null, uuid(text(p, "userId")), null, "cancelled", null, null, at));
        case PLACED -> placed(event, p, at);
        default -> throw new InvalidEventException("Loại sự kiện không hỗ trợ: " + event.type());
      };
    } catch (InvalidEventException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new InvalidEventException("payload " + event.type() + " sai định dạng: " + e.getMessage());
    }
  }

  private static List<OrderEventMessage> placed(DomainEvent event, JsonNode p, Instant at) {
    UUID userId = uuid(text(p, "userId"));
    JsonNode orders = p.path("orders");
    if (!orders.isArray() || orders.isEmpty()) throw new InvalidEventException("order.placed thiếu orders[]");
    List<OrderEventMessage> out = new ArrayList<>();
    for (JsonNode o : orders) {
      UUID orderId = uuid(text(o, "id"));
      // Mỗi đơn con một eventId cố định → giao lại sự kiện vẫn chống trùng được
      UUID eventId = event.id() == null || orderId == null ? null
          : UUID.nameUUIDFromBytes((event.id() + ":" + orderId).getBytes(StandardCharsets.UTF_8));
      out.add(new OrderEventMessage(eventId, PLACED, orderId, text(o, "orderCode"), userId, null, "pending",
          null, null, at));
    }
    return out;
  }

  private static String text(JsonNode node, String field) {
    JsonNode v = node.path(field);
    return v.isMissingNode() || v.isNull() ? null : v.asString();
  }

  private static UUID uuid(String s) {
    return s == null || s.isBlank() ? null : UUID.fromString(s);
  }
}
