package vn.shopnova.notification.order;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.NonRetryableEventException;
import vn.shopnova.notification.inbox.NotificationStore;
import vn.shopnova.notification.messaging.dto.OrderEventMessage;
import vn.shopnova.notification.socket.RealtimeGateway;
import vn.shopnova.notification.socket.Rooms;

/**
 * Nghiệp vụ "Thông báo đơn hàng" (Lab 04 phần D): kiểm tra message → chống trùng → hỏi order-service
 * (RestClient, đồng bộ) trạng thái thật của đơn → lưu thông báo vào hộp thư của khách (Redis) →
 * đẩy realtime {@code notification:new} qua Socket.IO.
 */
@Service
public class OrderNotificationService {

  private static final Logger log = LoggerFactory.getLogger(OrderNotificationService.class);

  static final Set<String> EVENT_TYPES = Set.of("order.placed", "order.status-changed", "order.cancelled");
  static final Set<String> STATUSES = Set.of("pending", "confirmed", "shipping", "delivered", "cancelled");
  public static final String SOCKET_EVENT = "notification:new";

  /** Dữ liệu sự kiện sai — không thử lại, StreamEventConsumer chuyển thẳng sang stream {@code shopnova:events:dead}. */
  public static class InvalidEventException extends NonRetryableEventException {
    public InvalidEventException(String message) {
      super(message);
    }
  }

  public enum Result { PROCESSED, DUPLICATE }

  private final OrderClient orders;
  private final NotificationStore store;
  private final RealtimeGateway gateway;

  public OrderNotificationService(OrderClient orders, NotificationStore store, RealtimeGateway gateway) {
    this.orders = orders;
    this.store = store;
    this.gateway = gateway;
  }

  /** Danh sách lỗi dữ liệu (rỗng = hợp lệ). */
  public static List<String> validate(OrderEventMessage e) {
    List<String> errors = new ArrayList<>();
    if (e == null) return List.of("message rỗng");
    if (e.eventId() == null) errors.add("thiếu eventId");
    if (e.eventType() == null || !EVENT_TYPES.contains(e.eventType())) errors.add("eventType không hợp lệ: " + e.eventType());
    if (e.orderId() == null) errors.add("thiếu orderId");
    if (e.userId() == null) errors.add("thiếu userId");
    if (e.status() == null || !STATUSES.contains(e.status())) errors.add("status không hợp lệ: " + e.status());
    if (e.totalAmount() != null && e.totalAmount().signum() < 0) errors.add("totalAmount âm");
    return errors;
  }

  public Result handle(OrderEventMessage event) {
    List<String> errors = validate(event);
    if (!errors.isEmpty()) throw new InvalidEventException(String.join("; ", errors));

    String eventId = event.eventId().toString();
    if (!store.markProcessing(eventId)) {
      log.info("Bỏ qua sự kiện trùng {} ({})", eventId, event.eventType());
      return Result.DUPLICATE;
    }
    try {
      // Giao tiếp đồng bộ: xác minh đơn có thật, đúng chủ đơn, lấy trạng thái mới nhất
      JsonNode order;
      try {
        order = orders.getOrder(event.orderId());
      } catch (ApiException ex) {
        if (ex.status().value() == HttpStatus.NOT_FOUND.value()) {
          throw new InvalidEventException("Đơn hàng " + event.orderId() + " không tồn tại");
        }
        throw ex; // 503: order-service tạm lỗi → để pending, StreamEventConsumer thử lại
      }
      String ownerId = order == null ? null : text(order, "userId");
      if (ownerId == null || !ownerId.equals(event.userId().toString())) {
        throw new InvalidEventException("userId của sự kiện không khớp chủ đơn " + event.orderId());
      }

      Map<String, Object> n = build(event, order);
      String userId = event.userId().toString();
      store.add(userId, n);
      gateway.emit(Rooms.user(userId), SOCKET_EVENT, n);
      log.info("Đã tạo thông báo '{}' cho user {} (đơn {})", n.get("title"), userId, n.get("orderCode"));
      return Result.PROCESSED;
    } catch (RuntimeException ex) {
      store.unmark(eventId);
      throw ex;
    }
  }

  /** Nội dung thông báo; trạng thái lấy từ order-service (nguồn sự thật), thiếu thì dùng của sự kiện. */
  static Map<String, Object> build(OrderEventMessage e, JsonNode order) {
    String status = order == null ? null : text(order, "status");
    if (status == null) status = e.status();
    String code = order == null ? null : text(order, "orderCode");
    if (code == null) code = e.orderCode() == null ? e.orderId().toString() : e.orderCode();
    BigDecimal total = e.totalAmount();
    if (order != null && order.path("totalAmount").isNumber()) total = order.path("totalAmount").decimalValue();

    String title;
    String message;
    if ("order.placed".equals(e.eventType())) {
      title = "Đặt hàng thành công";
      message = "Đơn " + code + (total == null ? "" : " (" + vnd(total) + "đ)") + " đã được tiếp nhận.";
    } else {
      title = switch (status) {
        case "confirmed" -> "Đơn hàng đã được xác nhận";
        case "shipping" -> "Đơn hàng đang được giao";
        case "delivered" -> "Giao hàng thành công";
        case "cancelled" -> "Đơn hàng đã bị hủy";
        default -> "Cập nhật đơn hàng";
      };
      message = "Đơn " + code + ": " + title.toLowerCase(Locale.ROOT) + ".";
    }
    String paymentStatus = order == null ? null : text(order, "paymentStatus");
    if (paymentStatus == null) paymentStatus = e.paymentStatus();

    Map<String, Object> n = new LinkedHashMap<>();
    n.put("id", e.eventId().toString());
    n.put("type", e.eventType());
    n.put("title", title);
    n.put("message", message);
    n.put("orderId", e.orderId().toString());
    n.put("orderCode", code);
    n.put("status", status);
    n.put("paymentStatus", paymentStatus);
    n.put("createdAt", (e.occurredAt() == null ? Instant.now() : e.occurredAt()).toString());
    return n;
  }

  private static String text(JsonNode node, String field) {
    JsonNode v = node.path(field);
    if (v.isMissingNode() || v.isNull()) return null;
    String s = v.asString();
    return s == null || s.isBlank() ? null : s;
  }

  private static String vnd(BigDecimal amount) {
    DecimalFormat f = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.ROOT));
    return f.format(amount).replace(',', '.');
  }
}
