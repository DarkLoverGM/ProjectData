package vn.shopnova.common.messaging;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/** Đẩy sự kiện chưa phát từ outbox lên Redis Stream (FOR UPDATE SKIP LOCKED: an toàn khi chạy nhiều instance). */
public class OutboxRelay {

  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;
  private final StringRedisTemplate redis;
  private final MessagingProperties props;
  private final String source;
  private long lastWarnAt;

  public OutboxRelay(
      JdbcTemplate jdbc,
      TransactionTemplate tx,
      StringRedisTemplate redis,
      MessagingProperties props,
      String source) {
    this.jdbc = jdbc;
    this.tx = tx;
    this.redis = redis;
    this.props = props;
    this.source = source;
  }

  @Scheduled(fixedDelayString = "${shopnova.messaging.relay-interval-ms:500}")
  public void relay() {
    try {
      Integer sent;
      do {
        sent = tx.execute(status -> relayBatch());
      } while (sent != null && sent == 100);
    } catch (RuntimeException e) {
      long now = System.currentTimeMillis();
      if (now - lastWarnAt > 30_000) {
        lastWarnAt = now;
        log.warn("Chưa đẩy được outbox lên Redis: {}", e.getMessage());
      }
    }
  }

  private int relayBatch() {
    List<Map<String, Object>> rows =
        jdbc.queryForList(
            "SELECT id::text AS id, type, payload::text AS payload, created_at FROM outbox_event "
                + "WHERE published_at IS NULL ORDER BY created_at LIMIT 100 FOR UPDATE SKIP LOCKED");
    for (Map<String, Object> row : rows) {
      Map<String, String> fields = new LinkedHashMap<>();
      fields.put("id", (String) row.get("id"));
      fields.put("type", (String) row.get("type"));
      fields.put("source", source);
      Object created = row.get("created_at");
      Instant at = created instanceof Timestamp ts ? ts.toInstant() : Instant.now();
      fields.put("occurredAt", at.toString());
      fields.put("payload", (String) row.get("payload"));
      MapRecord<String, String, String> record =
          StreamRecords.newRecord().in(props.stream()).ofMap(fields);
      redis.opsForStream().add(record);
      jdbc.update(
          "UPDATE outbox_event SET published_at = now() WHERE id = ?::uuid", row.get("id"));
    }
    if (!rows.isEmpty()) {
      // Dọn outbox cũ đã phát (giữ 3 ngày để tra cứu) và giới hạn độ dài stream
      jdbc.update(
          "DELETE FROM outbox_event WHERE published_at < now() - interval '3 days'");
      redis.opsForStream().trim(props.stream(), 200_000, true);
    }
    return rows.size();
  }
}
