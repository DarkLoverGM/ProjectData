package vn.shopnova.order.messaging;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;

/** Lab 04 phần B/C: gửi yêu cầu gửi Email lên Redis Stream (XADD). Redis lỗi → ném DataAccessException. */
@Component
public class EmailProducer {

  private static final Logger log = LoggerFactory.getLogger(EmailProducer.class);

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;

  public EmailProducer(StringRedisTemplate redis, ObjectMapper mapper) {
    this.redis = redis;
    this.mapper = mapper;
  }

  /** Phần B: message String. Trả về id message trong stream. */
  public String sendMessage(String message) {
    String id = add(DemoStreams.EMAIL_STREAM, Map.of(DemoStreams.FIELD_MESSAGE, message));
    log.info("Producer - Đã gửi Message {}: {}", id, message);
    return id;
  }

  /** Phần C: message JSON (record DTO serialize bằng Jackson của Spring). */
  public String sendJson(OrderEmailMessage message) {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put(DemoStreams.FIELD_TYPE, OrderEmailMessage.class.getSimpleName());
    fields.put(DemoStreams.FIELD_PAYLOAD, mapper.writeValueAsString(message));
    String id = add(DemoStreams.EMAIL_JSON_STREAM, fields);
    log.info("Producer - Đã gửi JSON Message {}: {}", id, fields.get(DemoStreams.FIELD_PAYLOAD));
    return id;
  }

  private String add(String stream, Map<String, String> fields) {
    RecordId id = redis.opsForStream().add(StreamRecords.newRecord().in(stream).ofMap(fields));
    redis.opsForStream().trim(stream, DemoStreams.MAX_LEN, true);
    return id == null ? null : id.getValue();
  }
}
