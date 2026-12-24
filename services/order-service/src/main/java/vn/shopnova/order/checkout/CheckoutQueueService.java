package vn.shopnova.order.checkout;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;
import vn.shopnova.common.messaging.RealtimePublisher;
import vn.shopnova.order.order.OrderDtos.CreateOrderDto;

/**
 * Hàng đợi mua hàng công bằng (FIFO) trên Redis — thay cho BullMQ bên NestJS:
 * <ul>
 *   <li>Mỗi user chỉ giữ 1 chỗ trong hàng ({@code SET checkout:user:{id} NX EX 300}).</li>
 *   <li>Job nằm trong list {@code checkout:queue}; đúng 1 worker toàn cụm ({@link CheckoutWorker},
 *       khóa phân tán có gia hạn) xử lý tuần tự → không oversell, mã giảm giá không vượt lượt.</li>
 *   <li>Request HTTP chờ kết quả của chính job mình bằng BLPOP {@code checkout:result:{jobId}} tối
 *       đa 120s (virtual thread nên chặn được).</li>
 *   <li>Realtime {@code queue:status} cho user, {@code queue:metrics} cho admin.</li>
 * </ul>
 */
@Service
public class CheckoutQueueService {

  private static final Logger log = LoggerFactory.getLogger(CheckoutQueueService.class);

  static final String QUEUE_KEY = "checkout:queue";
  static final String PROCESSED_KEY = "checkout:processed";
  static final String ACTIVE_KEY = "checkout:active";
  static final String JOB_PREFIX = "checkout:job:";
  static final String RESULT_PREFIX = "checkout:result:";
  static final Duration USER_LOCK_TTL = Duration.ofSeconds(300);
  static final Duration JOB_TTL = Duration.ofMinutes(10);
  static final Duration RESULT_TTL = Duration.ofMinutes(5);
  static final long WAIT_TIMEOUT_MS = 120_000;

  static final String UNAVAILABLE = "Hàng đợi đặt hàng đang không khả dụng, vui lòng thử lại sau.";
  static final String BUSY =
      "Bạn đang có một đơn hàng đang được xử lý trong hàng đợi, vui lòng chờ hoàn tất.";
  static final String STILL_WAITING =
      "Đơn hàng vẫn đang chờ xử lý, vui lòng kiểm tra lại trong mục Đơn hàng của tôi.";
  static final String FAILED = "Không thể xử lý đơn hàng, vui lòng thử lại.";

  static String userLockKey(String userId) {
    return "checkout:user:" + userId;
  }

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;
  private final RealtimePublisher realtime;
  private final AtomicLong lastWarnAt = new AtomicLong();

  public CheckoutQueueService(StringRedisTemplate redis, ObjectMapper mapper, RealtimePublisher realtime) {
    this.redis = redis;
    this.mapper = mapper;
    this.realtime = realtime;
  }

  public Map<String, Object> getMetrics() {
    Long inQueue = redis.opsForList().size(QUEUE_KEY);
    Boolean active = redis.hasKey(ACTIVE_KEY);
    String processed = redis.opsForValue().get(PROCESSED_KEY);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("inQueue", inQueue == null ? 0 : inQueue);
    out.put("processing", Boolean.TRUE.equals(active));
    out.put("processedCount", processed == null ? 0 : Long.parseLong(processed));
    return out;
  }

  /** Metrics cho route GET /queue-metrics: Redis lỗi → 503. */
  public Map<String, Object> metricsOrUnavailable() {
    try {
      return getMetrics();
    } catch (RuntimeException e) {
      warnThrottled(e);
      throw ApiException.serviceUnavailable(UNAVAILABLE);
    }
  }

  /** Đưa đơn vào hàng và chờ kết quả (đơn hoặc lỗi nghiệp vụ nguyên văn). */
  public JsonNode enqueue(String userId, CreateOrderDto dto, String idempotencyKey) {
    String lockKey = userLockKey(userId);
    Boolean locked;
    try {
      locked = redis.opsForValue().setIfAbsent(lockKey, "1", USER_LOCK_TTL);
    } catch (RuntimeException e) {
      warnThrottled(e);
      throw ApiException.serviceUnavailable(UNAVAILABLE);
    }
    if (!Boolean.TRUE.equals(locked)) {
      throw ApiException.tooManyRequests(BUSY);
    }

    String jobId = UUID.randomUUID().toString();
    CheckoutJob job = new CheckoutJob(jobId, userId, dto.withoutPow(), idempotencyKey, System.currentTimeMillis());
    try {
      redis.opsForValue().set(JOB_PREFIX + jobId, mapper.writeValueAsString(job), JOB_TTL);
      redis.opsForList().rightPush(QUEUE_KEY, jobId);
    } catch (RuntimeException e) {
      warnThrottled(e);
      safeDelete(lockKey);
      safeDelete(JOB_PREFIX + jobId);
      throw ApiException.serviceUnavailable(UNAVAILABLE);
    }
    Thread.ofVirtual().start(this::broadcastPositions);

    CheckoutJob.Result result = awaitResult(jobId);
    if (result.ok()) {
      return result.order();
    }
    HttpStatus status = HttpStatus.resolve(result.status());
    if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
    Map<String, Object> body = result.body() != null ? result.body() : ErrorBodies.of(status, FAILED);
    Object msg = body.get("message");
    throw ApiException.withBody(status, msg == null ? FAILED : msg.toString(), body);
  }

  private CheckoutJob.Result awaitResult(String jobId) {
    long deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MS;
    String key = RESULT_PREFIX + jobId;
    try {
      while (true) {
        long left = deadline - System.currentTimeMillis();
        if (left <= 0) {
          // Job vẫn trong hàng và sẽ được xử lý; gửi lại cùng Idempotency-Key sẽ nhận đúng đơn đó
          throw ApiException.serviceUnavailable(STILL_WAITING);
        }
        // BLPOP từng đoạn ngắn để không vượt command timeout của Lettuce
        String json = redis.opsForList().leftPop(key, Duration.ofMillis(Math.min(5_000, Math.max(1_000, left))));
        if (json != null) {
          safeDelete(key);
          // Giữ nguyên tiền numeric(12,2) dạng BigDecimal (không đổi sang double)
          return mapper.readerFor(CheckoutJob.Result.class)
              .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
              .readValue(json);
        }
      }
    } catch (ApiException e) {
      throw e;
    } catch (RuntimeException e) {
      log.error("Đặt hàng lỗi khi chờ kết quả job {}: {}", jobId, e.getMessage());
      throw ApiException.internal(FAILED);
    }
  }

  // ---------------------------------------------------------------- dùng bởi CheckoutWorker

  void emitStatus(String userId, String status) {
    long total;
    try {
      Long n = redis.opsForList().size(QUEUE_KEY);
      total = n == null ? 0 : n;
    } catch (RuntimeException e) {
      total = 0;
    }
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("status", status);
    data.put("position", 0);
    data.put("totalInQueue", total);
    realtime.toUser(userId, "queue:status", data);
  }

  /** Báo vị trí cho từng user đang chờ (theo thứ tự vào hàng) và số liệu cho Admin. */
  void broadcastPositions() {
    try {
      List<String> jobIds = redis.opsForList().range(QUEUE_KEY, 0, -1);
      if (jobIds != null && !jobIds.isEmpty()) {
        List<String> keys = new ArrayList<>(jobIds.size());
        for (String id : jobIds) keys.add(JOB_PREFIX + id);
        List<String> jobs = redis.opsForValue().multiGet(keys);
        int total = jobIds.size();
        for (int i = 0; jobs != null && i < jobs.size(); i++) {
          String json = jobs.get(i);
          if (json == null) continue;
          JsonNode job = mapper.readTree(json);
          Map<String, Object> data = new LinkedHashMap<>();
          data.put("status", "queued");
          data.put("position", i + 1);
          data.put("totalInQueue", total);
          realtime.toUser(job.path("userId").asString(), "queue:status", data);
        }
      }
      realtime.toAdmins("queue:metrics", getMetrics());
    } catch (RuntimeException e) {
      log.warn("Không đọc được trạng thái hàng đợi: {}", e.getMessage());
    }
  }

  void safeDelete(String key) {
    try {
      redis.delete(key);
    } catch (RuntimeException ignored) {
      // khóa tự hết hạn
    }
  }

  /** Redis mất kết nối thì mọi lệnh đều lỗi liên tục: chỉ ghi log tối đa 1 lần / 30s. */
  void warnThrottled(Exception e) {
    long now = System.currentTimeMillis();
    long last = lastWarnAt.get();
    if (now - last >= 30_000 && lastWarnAt.compareAndSet(last, now)) {
      log.warn("Lỗi Redis của hàng đợi checkout: {}", e.getMessage());
    }
  }
}
