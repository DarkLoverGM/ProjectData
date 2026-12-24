package vn.shopnova.common.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Đọc Redis Stream sự kiện miền theo consumer group = tên service, giao cho các
 * {@link DomainEventHandler}. Đảm bảo at-least-once: chỉ ACK khi mọi handler chạy xong;
 * lỗi thì để pending và thử lại; quá {@value #MAX_ATTEMPTS} lần thì chuyển sang stream "dead".
 * Handler ném {@link NonRetryableEventException} (dữ liệu sai) thì chuyển sang "dead" ngay.
 * Nếu service có DB, mỗi handler chạy trong transaction kèm bản ghi processed_event để chống trùng.
 */
public class StreamEventConsumer implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(StreamEventConsumer.class);
  private static final int MAX_ATTEMPTS = 10;
  private static final Duration PENDING_RETRY_EVERY = Duration.ofSeconds(15);

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;
  private final MessagingProperties props;
  private final String group;
  private final List<DomainEventHandler> handlers;
  private final EventHandlingStrategy strategy;
  private final Map<String, Integer> attempts = new ConcurrentHashMap<>();

  private volatile boolean running;
  private Thread worker;
  private Instant lastPendingScan = Instant.EPOCH;
  private long lastWarnAt;

  public StreamEventConsumer(
      StringRedisTemplate redis,
      ObjectMapper mapper,
      MessagingProperties props,
      String group,
      List<DomainEventHandler> handlers,
      EventHandlingStrategy strategy) {
    this.redis = redis;
    this.mapper = mapper;
    this.props = props;
    this.group = group;
    this.handlers = handlers;
    this.strategy = strategy == null ? EventHandlingStrategy.DIRECT : strategy;
  }

  @Override
  public void start() {
    if (handlers.isEmpty() || !props.consumerEnabled()) return;
    running = true;
    worker = Thread.ofPlatform().daemon().name("event-consumer-" + group).start(this::loop);
    log.info(
        "Đang nghe sự kiện {} (group {}) cho: {}",
        props.stream(),
        group,
        handlers.stream().flatMap(h -> h.eventTypes().stream()).sorted().toList());
  }

  @Override
  public void stop() {
    running = false;
    if (worker != null) worker.interrupt();
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  private void ensureGroup() {
    try {
      if (!Boolean.TRUE.equals(redis.hasKey(props.stream()))) {
        // Tạo stream rỗng để XGROUP CREATE không lỗi
        redis.opsForStream()
            .add(StreamRecords.newRecord().in(props.stream()).ofMap(Map.of("type", "__init__")));
      }
      redis.opsForStream().createGroup(props.stream(), ReadOffset.from(props.newGroupOffset()), group);
    } catch (RedisSystemException e) {
      if (e.getMessage() == null || !e.getMessage().contains("BUSYGROUP")) {
        if (e.getCause() == null || e.getCause().getMessage() == null
            || !e.getCause().getMessage().contains("BUSYGROUP")) {
          throw e;
        }
      }
    }
  }

  private void loop() {
    boolean groupReady = false;
    while (running) {
      try {
        if (!groupReady) {
          ensureGroup();
          groupReady = true;
        }
        Consumer consumer = Consumer.from(group, group);
        boolean scanPending = Duration.between(lastPendingScan, Instant.now()).compareTo(PENDING_RETRY_EVERY) > 0;
        List<MapRecord<String, Object, Object>> records;
        if (scanPending) {
          lastPendingScan = Instant.now();
          records = redis.opsForStream()
              .read(consumer, StreamReadOptions.empty().count(50),
                  StreamOffset.create(props.stream(), ReadOffset.from("0")));
        } else {
          records = redis.opsForStream()
              .read(consumer, StreamReadOptions.empty().count(50).block(Duration.ofSeconds(2)),
                  StreamOffset.create(props.stream(), ReadOffset.lastConsumed()));
        }
        if (records == null) continue;
        for (MapRecord<String, Object, Object> r : records) {
          process(r);
        }
      } catch (RuntimeException e) {
        if (!running) return;
        groupReady = false;
        long now = System.currentTimeMillis();
        if (now - lastWarnAt > 30_000) {
          lastWarnAt = now;
          log.warn("Lỗi đọc Redis Stream {}: {}", props.stream(), e.getMessage());
        }
        sleep(2000);
      }
    }
  }

  void process(MapRecord<String, Object, Object> record) {
    Map<Object, Object> f = record.getValue();
    String type = str(f.get("type"));
    String recordId = record.getId().getValue();
    List<DomainEventHandler> targets = new ArrayList<>();
    for (DomainEventHandler h : handlers) {
      if (type != null && h.eventTypes().contains(type)) targets.add(h);
    }
    if (targets.isEmpty()) {
      ack(recordId);
      return;
    }
    DomainEvent event;
    try {
      event = new DomainEvent(
          str(f.get("id")),
          type,
          str(f.get("source")),
          f.get("occurredAt") == null ? Instant.now() : Instant.parse(str(f.get("occurredAt"))),
          mapper.readTree(str(f.get("payload"))));
    } catch (RuntimeException e) {
      log.error("Sự kiện {} sai định dạng, bỏ qua: {}", recordId, e.getMessage());
      ack(recordId);
      return;
    }

    boolean allOk = true;
    String lastError = null;
    for (DomainEventHandler h : targets) {
      try {
        runHandler(h, event);
      } catch (NonRetryableEventException e) {
        log.error("Sự kiện {} ({}) không hợp lệ với {}, chuyển sang {}: {}", event.type(), event.id(),
            h.getClass().getSimpleName(), props.deadStream(), e.getMessage());
        deadLetter(recordId, f, e.getMessage());
        return;
      } catch (Exception e) {
        allOk = false;
        lastError = e.getMessage();
        log.warn("Xử lý sự kiện {} ({}) bằng {} lỗi: {}", event.type(), event.id(),
            h.getClass().getSimpleName(), e.getMessage());
      }
    }
    if (allOk) {
      attempts.remove(recordId);
      ack(recordId);
      return;
    }
    int n = attempts.merge(recordId, 1, Integer::sum);
    if (n >= MAX_ATTEMPTS) {
      log.error("Sự kiện {} ({}) lỗi {} lần, chuyển sang {}", event.type(), event.id(), n, props.deadStream());
      deadLetter(recordId, f, lastError);
    }
  }

  /** Chép bản ghi sang stream dead (kèm group lỗi + lý do) rồi ACK để không giao lại. */
  private void deadLetter(String recordId, Map<Object, Object> fields, String error) {
    Map<String, String> copy = new java.util.LinkedHashMap<>();
    fields.forEach((k, v) -> copy.put(str(k), str(v)));
    copy.put("failedGroup", group);
    copy.put("originalId", recordId);
    if (error != null) copy.put("error", error);
    redis.opsForStream().add(StreamRecords.newRecord().in(props.deadStream()).ofMap(copy));
    attempts.remove(recordId);
    ack(recordId);
  }

  private void runHandler(DomainEventHandler h, DomainEvent event) throws Exception {
    strategy.run(h, event);
  }

  private void ack(String recordId) {
    redis.opsForStream().acknowledge(props.stream(), group, recordId);
  }

  private static String str(Object o) {
    return o == null ? null : o.toString();
  }

  private static void sleep(long ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
