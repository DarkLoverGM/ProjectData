package vn.shopnova.order.checkout;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;
import vn.shopnova.order.order.OrderService;

/**
 * Worker duy nhất của hàng đợi đặt hàng trên toàn cụm: instance nào giữ khóa
 * {@code checkout:worker} (SET NX PX + gia hạn mỗi 10s bằng Lua so khớp token) mới lấy job.
 * Instance khác đứng chờ và tiếp quản khi khóa hết hạn (instance giữ khóa chết).
 */
@Component
public class CheckoutWorker implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(CheckoutWorker.class);

  static final String WORKER_LOCK_KEY = "checkout:worker";
  static final Duration LOCK_TTL = Duration.ofSeconds(30);
  static final long RENEW_EVERY_MS = 10_000;

  private static final DefaultRedisScript<Long> RENEW = new DefaultRedisScript<>(
      "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('pexpire', KEYS[1], ARGV[2]) else return 0 end",
      Long.class);
  private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
      "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
      Long.class);

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;
  private final CheckoutQueueService queue;
  private final OrderService orders;
  private final String token = UUID.randomUUID().toString();

  private volatile boolean running;
  private volatile boolean leader;
  private Thread thread;
  private ScheduledExecutorService renewer;

  public CheckoutWorker(StringRedisTemplate redis, ObjectMapper mapper, CheckoutQueueService queue,
      OrderService orders) {
    this.redis = redis;
    this.mapper = mapper;
    this.queue = queue;
    this.orders = orders;
  }

  @Override
  public void start() {
    running = true;
    renewer = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("checkout-worker-renew").factory());
    renewer.scheduleWithFixedDelay(this::renew, RENEW_EVERY_MS, RENEW_EVERY_MS, TimeUnit.MILLISECONDS);
    thread = Thread.ofVirtual().name("checkout-worker").start(this::loop);
    log.info("Đã bật worker hàng đợi checkout trên Redis");
  }

  @Override
  public void stop() {
    running = false;
    if (thread != null) {
      try {
        thread.join(Duration.ofSeconds(10)); // chờ job đang chạy xong
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    if (renewer != null) renewer.shutdownNow();
    if (leader) {
      try {
        redis.execute(RELEASE, List.of(WORKER_LOCK_KEY), token);
      } catch (RuntimeException ignored) {
        // khóa tự hết hạn
      }
      leader = false;
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  /** Dừng worker trước khi đóng kết nối Redis / DataSource. */
  @Override
  public int getPhase() {
    return Integer.MAX_VALUE - 100;
  }

  boolean isLeader() {
    return leader;
  }

  private void loop() {
    while (running) {
      try {
        if (!leader) {
          leader = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(WORKER_LOCK_KEY, token, LOCK_TTL));
          if (!leader) {
            sleep(2_000);
            continue;
          }
          log.info("Instance này đang giữ vai trò worker hàng đợi checkout");
        }
        String jobId = redis.opsForList().leftPop(CheckoutQueueService.QUEUE_KEY, Duration.ofSeconds(2));
        if (jobId != null) process(jobId);
      } catch (RuntimeException e) {
        queue.warnThrottled(e);
        sleep(2_000);
      }
    }
  }

  private void renew() {
    if (!leader) return;
    try {
      Long ok = redis.execute(RENEW, List.of(WORKER_LOCK_KEY), token, String.valueOf(LOCK_TTL.toMillis()));
      if (ok == null || ok == 0) {
        leader = false;
        log.warn("Mất khóa worker hàng đợi checkout, instance khác sẽ tiếp quản");
      }
    } catch (RuntimeException e) {
      queue.warnThrottled(e);
    }
  }

  void process(String jobId) {
    String jobJson = redis.opsForValue().get(CheckoutQueueService.JOB_PREFIX + jobId);
    if (jobJson == null) return; // job hết hạn (request đã bỏ đi từ lâu)
    CheckoutJob job = mapper.readValue(jobJson, CheckoutJob.class);
    CheckoutJob.Result result;
    try {
      redis.opsForValue().set(CheckoutQueueService.ACTIVE_KEY, jobId, Duration.ofSeconds(300));
      queue.emitStatus(job.userId(), "processing");
      Thread.ofVirtual().start(queue::broadcastPositions);
      JsonNode order = orders.create(job.userId(), job.dto(), job.idempotencyKey());
      result = new CheckoutJob.Result(true, order, 200, null);
      safeIncrProcessed();
      queue.emitStatus(job.userId(), "completed");
    } catch (ApiException e) {
      queue.emitStatus(job.userId(), "failed");
      Map<String, Object> body = e.body() != null ? e.body() : ErrorBodies.of(e.status(), e.getMessage());
      result = new CheckoutJob.Result(false, null, e.status().value(), body);
    } catch (RuntimeException e) {
      queue.emitStatus(job.userId(), "failed");
      log.error("Đặt hàng lỗi (job {}): {}", jobId, e.toString(), e);
      result = new CheckoutJob.Result(false, null, 500,
          ErrorBodies.of(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, CheckoutQueueService.FAILED));
    } finally {
      queue.safeDelete(CheckoutQueueService.userLockKey(job.userId()));
      queue.safeDelete(CheckoutQueueService.ACTIVE_KEY);
      queue.safeDelete(CheckoutQueueService.JOB_PREFIX + jobId);
    }
    try {
      String key = CheckoutQueueService.RESULT_PREFIX + jobId;
      redis.opsForList().rightPush(key, mapper.writeValueAsString(result));
      redis.expire(key, CheckoutQueueService.RESULT_TTL);
    } catch (RuntimeException e) {
      log.error("Không gửi được kết quả job {} cho request đang chờ: {}", jobId, e.getMessage());
    }
    Thread.ofVirtual().start(queue::broadcastPositions);
  }

  private void safeIncrProcessed() {
    try {
      redis.opsForValue().increment(CheckoutQueueService.PROCESSED_KEY);
    } catch (RuntimeException ignored) {
      // chỉ là số liệu
    }
  }

  private static void sleep(long ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
