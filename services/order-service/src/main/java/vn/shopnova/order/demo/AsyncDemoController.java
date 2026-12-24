package vn.shopnova.order.demo;

import jakarta.validation.Valid;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.common.web.RateLimit;
import vn.shopnova.order.messaging.DemoStreams;
import vn.shopnova.order.messaging.EmailConsumer;
import vn.shopnova.order.messaging.EmailProducer;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;
import vn.shopnova.order.messaging.dto.OrderEventMessage;

/**
 * Lab 04: so sánh thời gian phản hồi khi đặt hàng (xử lý 1 giây) + gửi Email (5 giây).
 * Nằm dưới {@code /api/orders/demo} để đi được qua API Gateway (route {@code /api/orders/**}).
 * Message Broker là Redis Streams (docs/CONTRACTS.md §8).
 *
 * <ul>
 *   <li>POST /sync — đồng bộ, ~6s, Request Thread = Email Thread.
 *   <li>POST /async — @Async, ~1s, Email chạy trên luồng khác.
 *   <li>POST /redis — XADD message String vào stream {@value DemoStreams#EMAIL_STREAM}, ~1s.
 *   <li>POST /redis-json — XADD record DTO dạng JSON vào {@value DemoStreams#EMAIL_JSON_STREAM}, ~1s.
 *   <li>GET /consumer, POST /consumer/stop|start — (Admin/Staff) xem / tạm dừng / chạy lại Consumer Email
 *       để kiểm thử message nằm chờ trong stream.
 *   <li>POST /order-event — (Admin/Staff) ghi thẳng một OrderEventMessage (sự kiện
 *       {@code order.status-changed}) vào outbox → {@code shopnova:events} để kiểm thử consumer của
 *       notification-service với dữ liệu hợp lệ / không hợp lệ.
 * </ul>
 */
@RestController
@RequestMapping("/api/orders/demo")
public class AsyncDemoController {

  private static final Logger log = LoggerFactory.getLogger(AsyncDemoController.class);
  static final long ORDER_MILLIS = 1000;

  private final EmailService emailService;
  private final EmailProducer emailProducer;
  private final EmailConsumer emailConsumer;
  private final OutboxEventPublisher outbox;
  private final TransactionTemplate tx;

  public AsyncDemoController(EmailService emailService, EmailProducer emailProducer, EmailConsumer emailConsumer,
      OutboxEventPublisher outbox, PlatformTransactionManager txm) {
    this.emailService = emailService;
    this.emailProducer = emailProducer;
    this.emailConsumer = emailConsumer;
    this.outbox = outbox;
    this.tx = new TransactionTemplate(txm);
  }

  @Public
  @RateLimit(limit = 60, windowMs = 60_000)
  @PostMapping("/sync")
  public Map<String, Object> sync() throws InterruptedException {
    long start = System.currentTimeMillis();
    saveOrder();
    emailService.sendEmail("Gửi Email xác nhận đơn hàng");
    return done("sync", start);
  }

  @Public
  @RateLimit(limit = 60, windowMs = 60_000)
  @PostMapping("/async")
  public Map<String, Object> async() throws InterruptedException {
    long start = System.currentTimeMillis();
    saveOrder();
    emailService.sendEmailAsync("Gửi Email xác nhận đơn hàng");
    return done("async", start);
  }

  @Public
  @RateLimit(limit = 60, windowMs = 60_000)
  @PostMapping("/redis")
  public Map<String, Object> redis() throws InterruptedException {
    long start = System.currentTimeMillis();
    saveOrder();
    // emailService.sendEmail(...) — đã thay bằng gửi Message lên Redis Stream
    String id = send(() -> emailProducer.sendMessage("Gửi Email xác nhận đơn hàng"));
    Map<String, Object> out = done("redis-stream-string", start);
    out.put("stream", DemoStreams.EMAIL_STREAM);
    out.put("messageId", id);
    return out;
  }

  @Public
  @RateLimit(limit = 60, windowMs = 60_000)
  @PostMapping("/redis-json")
  public Map<String, Object> redisJson(@Valid @RequestBody OrderEmailMessage body) throws InterruptedException {
    long start = System.currentTimeMillis();
    saveOrder();
    String id = send(() -> emailProducer.sendJson(body));
    Map<String, Object> out = done("redis-stream-json", start);
    out.put("stream", DemoStreams.EMAIL_JSON_STREAM);
    out.put("messageId", id);
    out.put("sent", body);
    return out;
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/consumer")
  public Map<String, Object> consumerStatus() {
    return send(emailConsumer::status);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping("/consumer/stop")
  public Map<String, Object> stopConsumer() {
    emailConsumer.pause();
    return send(emailConsumer::status);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping("/consumer/start")
  public Map<String, Object> startConsumer() {
    emailConsumer.start();
    return send(emailConsumer::status);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping("/order-event")
  public Map<String, Object> orderEvent(@RequestBody OrderEventMessage body) {
    OrderEventMessage event = new OrderEventMessage(
        body.eventId() == null ? UUID.randomUUID() : body.eventId(),
        body.eventType() == null || body.eventType().isBlank() ? OrderEventMessage.STATUS_CHANGED : body.eventType(),
        body.orderId(), body.orderCode(), body.userId(), body.shopId(), body.status(), body.paymentStatus(),
        body.totalAmount(), body.occurredAt() == null ? Instant.now() : body.occurredAt());
    // Luôn dùng loại order.status-changed (chỉ notification-service nghe) để dữ liệu thử không lọt vào
    // handler order.placed / order.cancelled của các service khác.
    String outboxId = send(() -> tx.execute(s -> outbox.publish(OrderEventMessage.STATUS_CHANGED, event)));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("message", "Đã ghi sự kiện vào outbox, relay sẽ đẩy lên Redis Stream shopnova:events");
    out.put("type", OrderEventMessage.STATUS_CHANGED);
    out.put("outboxId", outboxId);
    out.put("sent", event);
    return out;
  }

  private static void saveOrder() throws InterruptedException {
    log.info("Bắt đầu đặt hàng");
    log.info("Request Thread: {}", Thread.currentThread().getName());
    Thread.sleep(ORDER_MILLIS); // mô phỏng xử lý + lưu đơn hàng, không ghi CSDL
    log.info("Lưu đơn hàng thành công");
  }

  private static <T> T send(java.util.function.Supplier<T> action) {
    try {
      return action.get();
    } catch (DataAccessException e) {
      log.warn("Không gửi được Message lên Redis: {}", e.getMessage());
      throw ApiException.serviceUnavailable("Redis tạm thời không khả dụng, vui lòng thử lại sau.");
    }
  }

  private static Map<String, Object> done(String mode, long start) {
    log.info("Trả Response cho Client");
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("message", "Đặt hàng thành công");
    out.put("mode", mode);
    out.put("requestThread", Thread.currentThread().getName());
    out.put("elapsedMs", System.currentTimeMillis() - start);
    return out;
  }
}
