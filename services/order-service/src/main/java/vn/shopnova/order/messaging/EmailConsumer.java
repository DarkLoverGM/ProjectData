package vn.shopnova.order.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.order.demo.EmailService;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;

/**
 * Lab 04 phần B/C – Consumer: đọc 2 stream demo bằng consumer group {@value DemoStreams#GROUP}
 * (XREADGROUP, chạy trên luồng riêng nên EmailService không cần @Async), xử lý xong mới XACK.
 *
 * <ul>
 *   <li>Tắt Consumer (biến {@code REDIS_DEMO_CONSUMER_ENABLED=false} hoặc {@code POST /api/orders/demo/consumer/stop})
 *       → Producer vẫn gửi, message nằm chờ trong stream; bật lại thì nhận tiếp từ chỗ đã dừng.
 *   <li>Message đã nhận nhưng chưa ACK (service tắt giữa chừng) nằm trong pending list, được xử lý lại khi chạy lại.
 *   <li>Dữ liệu sai → {@code <stream>:dead}, ACK, không thử lại; lỗi khác thử lại tối đa {@value #MAX_ATTEMPTS} lần.
 * </ul>
 */
@Component
public class EmailConsumer implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(EmailConsumer.class);
  static final int MAX_ATTEMPTS = 3;
  private static final Duration PENDING_RETRY_EVERY = Duration.ofSeconds(30);
  private static final List<String> STREAMS = List.of(DemoStreams.EMAIL_STREAM, DemoStreams.EMAIL_JSON_STREAM);

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;
  private final EmailService emailService;
  private final boolean autoStartup;
  private final Map<String, Integer> attempts = new ConcurrentHashMap<>();

  private volatile boolean running;
  /** Tăng mỗi lần start: luồng cũ (đang chờ XREADGROUP / gửi Email dở) tự thoát khi thấy thế hệ mới. */
  private volatile int generation;
  private Thread worker;
  private Instant lastPendingScan = Instant.EPOCH;
  private long lastWarnAt;

  public EmailConsumer(StringRedisTemplate redis, ObjectMapper mapper, EmailService emailService,
      @Value("${shopnova.demo.email-consumer-enabled:true}") boolean autoStartup) {
    this.redis = redis;
    this.mapper = mapper;
    this.emailService = emailService;
    this.autoStartup = autoStartup;
  }

  // ------------------------------ vòng đời ------------------------------

  @Override
  public boolean isAutoStartup() {
    return autoStartup;
  }

  @Override
  public synchronized void start() {
    if (running) return;
    running = true;
    lastPendingScan = Instant.EPOCH; // bật lại → xử lý ngay message pending
    int gen = ++generation;
    worker = Thread.ofPlatform().daemon().name("redis-email-consumer-" + gen).start(() -> loop(gen));
    log.info("Consumer Email đang nghe {} (group {})", STREAMS, DemoStreams.GROUP);
  }

  /** Tạm dừng: message đang xử lý dở được làm nốt rồi mới dừng; message mới nằm chờ trong stream. */
  public synchronized void pause() {
    running = false;
    log.info("Consumer Email đã tạm dừng — message mới sẽ nằm chờ trong stream");
  }

  @Override
  public synchronized void stop() {
    running = false;
    if (worker != null) worker.interrupt();
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  /** Trạng thái cho endpoint demo: Consumer chạy hay không, số message chờ / đang pending mỗi stream. */
  public Map<String, Object> status() {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("running", running);
    out.put("group", DemoStreams.GROUP);
    for (String stream : STREAMS) {
      Map<String, Object> s = new LinkedHashMap<>();
      s.put("length", redis.opsForStream().size(stream));
      long pending = 0;
      long lag = 0;
      try {
        PendingMessagesSummary p = redis.opsForStream().pending(stream, DemoStreams.GROUP);
        pending = p == null ? 0 : p.getTotalPendingMessages();
        lag = redis.opsForStream().groups(stream).stream()
            .filter(g -> DemoStreams.GROUP.equals(g.groupName()))
            .mapToLong(g -> {
              Object v = g.getRaw().get("lag");
              return v instanceof Number n ? n.longValue() : 0;
            })
            .sum();
      } catch (RuntimeException e) {
        // stream / group chưa tồn tại
      }
      s.put("waiting", lag);
      s.put("pending", pending);
      s.put("dead", redis.opsForStream().size(DemoStreams.dead(stream)));
      out.put(stream, s);
    }
    return out;
  }

  // ------------------------------ đọc stream ------------------------------

  private void ensureGroups() {
    for (String stream : STREAMS) {
      try {
        redis.execute((RedisCallback<String>) c -> createGroup(c, stream));
      } catch (RuntimeException e) {
        if (!busyGroup(e)) throw e;
      }
    }
  }

  private static String createGroup(RedisConnection c, String stream) {
    // MKSTREAM: tạo luôn stream rỗng; đọc từ đầu stream để không bỏ sót message gửi trước khi Consumer chạy lần đầu
    return c.streamCommands().xGroupCreate(stream.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        DemoStreams.GROUP, ReadOffset.from("0"), true);
  }

  private static boolean busyGroup(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (t.getMessage() != null && t.getMessage().contains("BUSYGROUP")) return true;
    }
    return false;
  }

  @SuppressWarnings("unchecked")
  private void loop(int gen) {
    boolean groupReady = false;
    Consumer consumer = Consumer.from(DemoStreams.GROUP, DemoStreams.CONSUMER);
    while (running && gen == generation) {
      try {
        if (!groupReady) {
          ensureGroups();
          groupReady = true;
        }
        boolean scanPending =
            Duration.between(lastPendingScan, Instant.now()).compareTo(PENDING_RETRY_EVERY) > 0;
        StreamOffset<String>[] offsets = STREAMS.stream()
            .map(s -> StreamOffset.create(s, scanPending ? ReadOffset.from("0") : ReadOffset.lastConsumed()))
            .toArray(StreamOffset[]::new);
        List<MapRecord<String, Object, Object>> records;
        if (scanPending) {
          lastPendingScan = Instant.now();
          records = redis.opsForStream().read(consumer, StreamReadOptions.empty().count(10), offsets);
        } else {
          records = redis.opsForStream()
              .read(consumer, StreamReadOptions.empty().count(10).block(Duration.ofSeconds(2)), offsets);
        }
        if (records == null) continue;
        for (MapRecord<String, Object, Object> r : records) {
          if (!running || gen != generation) return; // tạm dừng: phần còn lại giữ pending, bật lại sẽ xử lý
          if (!process(r)) return; // bị ngắt khi đang gửi Email: message vẫn pending
        }
      } catch (RuntimeException e) {
        if (!running || gen != generation) return;
        groupReady = false;
        long now = System.currentTimeMillis();
        if (now - lastWarnAt > 30_000) {
          lastWarnAt = now;
          log.warn("Lỗi đọc Redis Stream demo Email: {}", e.getMessage());
        }
        sleep(2000);
      }
    }
  }

  /**
   * Xử lý 1 message; ACK khi xong hoặc khi chuyển sang dead. Trả về false nếu luồng bị ngắt
   * (message giữ nguyên trong pending list để xử lý lại).
   */
  boolean process(MapRecord<String, Object, Object> record) {
    String stream = record.getStream();
    String id = record.getId().getValue();
    Map<Object, Object> f = record.getValue();
    try {
      if (DemoStreams.EMAIL_JSON_STREAM.equals(stream)) {
        OrderEmailMessage message;
        try {
          message = mapper.readValue(str(f.get(DemoStreams.FIELD_PAYLOAD)), OrderEmailMessage.class);
        } catch (RuntimeException e) {
          message = null;
        }
        log.info("Consumer - Nhận JSON Message {}: {}", id, message == null ? f : message);
        if (message == null || !message.isValid()) {
          // Dữ liệu sai: không xử lý lại (tránh lặp vô hạn) → stream dead
          deadLetter(record, "Message Email không hợp lệ: " + (message == null ? f.get(DemoStreams.FIELD_PAYLOAD) : message));
          return true;
        }
        log.info("Consumer Thread: {}", Thread.currentThread().getName());
        emailService.sendEmail("Xác nhận đơn " + message.orderCode() + " (" + message.totalAmount()
            + "đ) tới " + message.customerName() + " <" + message.email() + ">");
      } else {
        String message = str(f.get(DemoStreams.FIELD_MESSAGE));
        log.info("Consumer - Nhận Message {}: {}", id, message);
        if (message == null || message.isBlank()) {
          deadLetter(record, "Message rỗng");
          return true;
        }
        log.info("Consumer Thread: {}", Thread.currentThread().getName());
        emailService.sendEmail(message);
      }
      attempts.remove(stream + "/" + id);
      ack(stream, id);
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.warn("Consumer bị dừng khi đang xử lý {} — message còn pending, sẽ xử lý lại", id);
      return false;
    } catch (RuntimeException e) {
      int n = attempts.merge(stream + "/" + id, 1, Integer::sum);
      log.warn("Xử lý message {} lỗi (lần {}): {}", id, n, e.getMessage());
      if (n >= MAX_ATTEMPTS) deadLetter(record, e.getMessage());
      return true;
    }
  }

  private void deadLetter(MapRecord<String, Object, Object> record, String error) {
    String stream = record.getStream();
    Map<String, String> copy = new LinkedHashMap<>();
    record.getValue().forEach((k, v) -> copy.put(str(k), str(v)));
    copy.put("originalId", record.getId().getValue());
    copy.put("error", error);
    redis.opsForStream().add(StreamRecords.newRecord().in(DemoStreams.dead(stream)).ofMap(copy));
    log.warn("Chuyển message {} sang {}: {}", record.getId().getValue(), DemoStreams.dead(stream), error);
    attempts.remove(stream + "/" + record.getId().getValue());
    ack(stream, record.getId().getValue());
  }

  private void ack(String stream, String id) {
    redis.opsForStream().acknowledge(stream, DemoStreams.GROUP, id);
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
