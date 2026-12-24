package vn.shopnova.common.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

/** ACK / thử lại / chuyển sang stream dead của consumer sự kiện miền (Redis là mock). */
class StreamEventConsumerTest {

  private StringRedisTemplate redis;
  private StreamOperations<String, Object, Object> streams;
  private final MessagingProperties props = new MessagingProperties(null, null, null, null, null);

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    redis = mock(StringRedisTemplate.class);
    streams = mock(StreamOperations.class);
    when(redis.opsForStream()).thenReturn(streams);
  }

  private StreamEventConsumer consumer(DomainEventHandler h) {
    return new StreamEventConsumer(redis, JsonMapper.builder().build(), props, "notification-service",
        List.of(h), EventHandlingStrategy.DIRECT);
  }

  private static MapRecord<String, Object, Object> record(String type, String payload) {
    return StreamRecords.newRecord().in("shopnova:events").withId(RecordId.of("1-0"))
        .ofMap(Map.<Object, Object>of("id", UUID.randomUUID().toString(), "type", type, "source", "order-service",
            "occurredAt", "2026-12-24T10:00:00Z", "payload", payload));
  }

  private static DomainEventHandler handler(Runnable body) {
    return new DomainEventHandler() {
      @Override
      public Set<String> eventTypes() {
        return Set.of("order.status-changed");
      }

      @Override
      public void handle(DomainEvent event) {
        body.run();
      }
    };
  }

  @Test
  void macDinh() {
    assertEquals("0", props.newGroupOffset());
    assertEquals("shopnova:events:dead", props.deadStream());
  }

  @Test
  void xuLyXongThiAck() {
    AtomicInteger calls = new AtomicInteger();
    consumer(handler(calls::incrementAndGet)).process(record("order.status-changed", "{}"));
    assertEquals(1, calls.get());
    verify(streams).acknowledge("shopnova:events", "notification-service", "1-0");
    verify(streams, never()).add(any(MapRecord.class));
  }

  @Test
  @SuppressWarnings("unchecked")
  void nonRetryableChuyenNgaySangDeadKemLyDo() {
    consumer(handler(() -> {
      throw new NonRetryableEventException("thiếu userId");
    })).process(record("order.status-changed", "{}"));

    ArgumentCaptor<MapRecord<String, String, String>> dead = ArgumentCaptor.forClass(MapRecord.class);
    verify(streams).add(dead.capture());
    assertEquals("shopnova:events:dead", dead.getValue().getStream());
    assertEquals("thiếu userId", dead.getValue().getValue().get("error"));
    assertEquals("notification-service", dead.getValue().getValue().get("failedGroup"));
    assertEquals("1-0", dead.getValue().getValue().get("originalId"));
    assertEquals("order.status-changed", dead.getValue().getValue().get("type"));
    verify(streams).acknowledge("shopnova:events", "notification-service", "1-0");
  }

  @Test
  void loiTamThoiDePendingDenLanThuThu10() {
    StreamEventConsumer c = consumer(handler(() -> {
      throw new IllegalStateException("order-service 503");
    }));
    MapRecord<String, Object, Object> r = record("order.status-changed", "{}");
    for (int i = 0; i < 9; i++) c.process(r);
    verify(streams, never()).acknowledge(any(String.class), any(String.class), any(String[].class));
    c.process(r);
    verify(streams, times(1)).add(any(MapRecord.class));
    verify(streams).acknowledge("shopnova:events", "notification-service", "1-0");
  }
}
