package vn.shopnova.common.messaging;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Transactional outbox: {@link #publish} ghi sự kiện vào bảng {@code outbox_event} của chính
 * service, TRONG transaction hiện tại. Chỉ khi transaction commit thì sự kiện mới tồn tại, sau đó
 * {@link OutboxRelay} đẩy lên Redis Stream. Nhờ vậy không bao giờ có chuyện "DB đã đổi mà sự kiện
 * bị mất" hay "sự kiện đã phát mà DB rollback".
 */
public class OutboxEventPublisher {

  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public OutboxEventPublisher(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  /** Gọi bên trong method {@code @Transactional}. Trả về id sự kiện. */
  public String publish(String type, Object payload) {
    String id = UUID.randomUUID().toString();
    jdbc.update(
        "INSERT INTO outbox_event (id, type, payload, created_at) VALUES (?::uuid, ?, ?::jsonb, ?)",
        id,
        type,
        mapper.writeValueAsString(payload),
        Timestamp.from(Instant.now()));
    return id;
  }
}
