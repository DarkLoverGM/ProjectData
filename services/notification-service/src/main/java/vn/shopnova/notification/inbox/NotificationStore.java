package vn.shopnova.notification.inbox;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Hộp thư thông báo của từng user trên Redis (notification-service không có database):
 * list {@code shopnova:notifications:{userId}} (mới nhất trước, giữ 50 cái) + bộ đếm chưa đọc.
 * Kèm khóa chống xử lý trùng sự kiện RabbitMQ theo {@code eventId}.
 */
@Component
public class NotificationStore {

  static final int MAX_ITEMS = 50;
  static final Duration KEEP = Duration.ofDays(30);
  static final Duration PROCESSED_TTL = Duration.ofDays(7);

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;

  public NotificationStore(StringRedisTemplate redis, ObjectMapper mapper) {
    this.redis = redis;
    this.mapper = mapper;
  }

  static String listKey(String userId) {
    return "shopnova:notifications:" + userId;
  }

  static String unreadKey(String userId) {
    return "shopnova:notifications:" + userId + ":unread";
  }

  static String processedKey(String eventId) {
    return "shopnova:notifications:processed:" + eventId;
  }

  /** true nếu eventId chưa từng được xử lý (đánh dấu luôn); false = message trùng. */
  public boolean markProcessing(String eventId) {
    return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(processedKey(eventId), "1", PROCESSED_TTL));
  }

  /** Xử lý lỗi → bỏ đánh dấu để lần thử lại được xử lý. */
  public void unmark(String eventId) {
    redis.delete(processedKey(eventId));
  }

  public void add(String userId, Map<String, Object> notification) {
    String key = listKey(userId);
    redis.opsForList().leftPush(key, mapper.writeValueAsString(notification));
    redis.opsForList().trim(key, 0, MAX_ITEMS - 1);
    redis.expire(key, KEEP);
    redis.opsForValue().increment(unreadKey(userId));
    redis.expire(unreadKey(userId), KEEP);
  }

  public List<Object> list(String userId) {
    List<String> raw = redis.opsForList().range(listKey(userId), 0, MAX_ITEMS - 1);
    List<Object> out = new ArrayList<>();
    if (raw != null) for (String s : raw) out.add(mapper.readValue(s, Object.class));
    return out;
  }

  public long unread(String userId) {
    String v = redis.opsForValue().get(unreadKey(userId));
    return v == null ? 0 : Long.parseLong(v);
  }

  public void markAllRead(String userId) {
    redis.delete(unreadKey(userId));
  }
}
