package vn.shopnova.order.demo;

import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.web.RateLimit;
import vn.shopnova.order.messaging.EmailProducer;
import vn.shopnova.order.messaging.OrderEventProducer;
import vn.shopnova.order.messaging.dto.OrderEmailMessage;
import vn.shopnova.order.messaging.dto.OrderEventMessage;

/**
 * Lab 04: so sánh thời gian phản hồi khi đặt hàng (xử lý 1 giây) + gửi Email (5 giây).
 * Nằm dưới {@code /api/orders/demo} để đi được qua API Gateway (route {@code /api/orders/**}).
 *
 * <ul>
 *   <li>POST /sync — đồng bộ, ~6s, Request Thread = Email Thread.
 *   <li>POST /async — @Async, ~1s, Email chạy trên luồng khác.
 *   <li>POST /rabbit — gửi message String vào {@code email.queue}, ~1s.
 *   <li>POST /rabbit-json — gửi record DTO dạng JSON qua Direct Exchange, ~1s.
 *   <li>POST /order-event — (Admin/Staff) đẩy thẳng một OrderEventMessage vào exchange nghiệp vụ
 *       để kiểm thử consumer của notification-service với dữ liệu hợp lệ / không hợp lệ.
 * </ul>
 */
@RestController
@RequestMapping("/api/orders/demo")
public class AsyncDemoController {

  private static final Logger log = LoggerFactory.getLogger(AsyncDemoController.class);
  static final long ORDER_MILLIS = 1000;

  private final EmailService emailService;
  private final EmailProducer emailProducer;
  private final OrderEventProducer orderEvents;

  public AsyncDemoController(EmailService emailService, EmailProducer emailProducer,
      OrderEventProducer orderEvents) {
    this.emailService = emailService;
    this.emailProducer = emailProducer;
    this.orderEvents = orderEvents;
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
  @PostMapping("/rabbit")
  public Map<String, Object> rabbit() throws InterruptedException {
    long start = System.currentTimeMillis();
    saveOrder();
    // emailService.sendEmail(...) — đã thay bằng gửi Message lên RabbitMQ
    send(() -> emailProducer.sendMessage("Gửi Email xác nhận đơn hàng"));
    return done("rabbitmq-string", start);
  }

  @Public
  @RateLimit(limit = 60, windowMs = 60_000)
  @PostMapping("/rabbit-json")
  public Map<String, Object> rabbitJson(@Valid @RequestBody OrderEmailMessage body) throws InterruptedException {
    long start = System.currentTimeMillis();
    saveOrder();
    send(() -> emailProducer.sendJson(body));
    Map<String, Object> out = done("rabbitmq-json", start);
    out.put("sent", body);
    return out;
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping("/order-event")
  public Map<String, Object> orderEvent(@RequestBody OrderEventMessage body) {
    String routingKey = body.eventType() == null || body.eventType().isBlank()
        ? "order.status-changed" : body.eventType();
    send(() -> orderEvents.sendRaw(routingKey, body));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("message", "Đã gửi sự kiện lên RabbitMQ");
    out.put("routingKey", routingKey);
    out.put("sent", body);
    return out;
  }

  private static void saveOrder() throws InterruptedException {
    log.info("Bắt đầu đặt hàng");
    log.info("Request Thread: {}", Thread.currentThread().getName());
    Thread.sleep(ORDER_MILLIS); // mô phỏng xử lý + lưu đơn hàng, không ghi CSDL
    log.info("Lưu đơn hàng thành công");
  }

  private static void send(Runnable publish) {
    try {
      publish.run();
    } catch (AmqpException e) {
      log.warn("Không gửi được Message lên RabbitMQ: {}", e.getMessage());
      throw ApiException.serviceUnavailable("RabbitMQ tạm thời không khả dụng, vui lòng thử lại sau.");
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
