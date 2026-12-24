package vn.shopnova.notification.socket;

import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import java.util.Map;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

/**
 * Nhận thông điệp {@code {"target":"user|admins|product","id":...,"event":...,"data":...}} trên
 * kênh Redis {@code shopnova:realtime} (do RealtimePublisher của các service phát) và đẩy tới phòng
 * Socket.IO tương ứng.
 */
@Component
public class RealtimeRedisListener implements MessageListener {

  private static final Logger log = LoggerFactory.getLogger(RealtimeRedisListener.class);

  private final RealtimeGateway gateway;
  private final ObjectReader reader;

  public RealtimeRedisListener(RealtimeGateway gateway, ObjectMapper mapper) {
    this.gateway = gateway;
    // Giữ nguyên số thập phân (tiền) khi chuyển sang object Java thuần cho netty-socketio
    this.reader = mapper.readerFor(Object.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  }

  @Override
  public void onMessage(Message message, byte[] pattern) {
    String raw = new String(message.getBody(), StandardCharsets.UTF_8);
    try {
      Routed r = parse(raw);
      if (r == null) {
        log.warn("Bỏ qua thông điệp realtime không hợp lệ: {}", abbreviate(raw));
        return;
      }
      gateway.emit(r.room(), r.event(), r.data());
    } catch (RuntimeException e) {
      log.warn("Không xử lý được thông điệp realtime: {} ({})", abbreviate(raw), e.getMessage());
    }
  }

  /** Phòng, tên sự kiện và dữ liệu (Map/List/scalar thuần Java) — null nếu thông điệp sai. */
  Routed parse(String raw) {
    if (!(reader.readValue(raw) instanceof Map<?, ?> msg)) return null;
    String event = text(msg.get("event"));
    if (event == null) return null;
    String room = Rooms.forTarget(text(msg.get("target")), text(msg.get("id")));
    if (room == null) return null;
    return new Routed(room, event, msg.get("data"));
  }

  private static String text(Object v) {
    if (v == null) return null;
    String s = v.toString();
    return s.isBlank() ? null : s;
  }

  private static String abbreviate(String s) {
    return s.length() > 300 ? s.substring(0, 300) + "..." : s;
  }

  record Routed(String room, String event, Object data) {}
}
