package com.yt.backend.demo;

import com.yt.backend.redis.RedisBroker;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Lab 04 - So sánh xử lý đồng bộ, @Async và Message Broker (Redis Streams).
 * Mô phỏng: xử lý đơn hàng 1 giây + gửi Email 5 giây.
 *  - POST /api/payments/demo/order-sync   : ~6 giây, cùng Request Thread
 *  - POST /api/payments/demo/order-async  : ~1 giây, Email chạy trên Thread task-N (@Async)
 *  - POST /api/payments/demo/order        : ~1 giây, Email được đưa vào Redis Stream, Consumer xử lý
 *  - POST /api/payments/demo/email        : gửi Message JSON (EmailMessage) vào Redis Stream
 *  - GET  /api/payments/demo/queues       : trạng thái Stream (length / pending / DLQ)
 */
@RestController
@RequestMapping("/api/payments/demo")
public class AsyncDemoController {

    private static final Logger log = LoggerFactory.getLogger(AsyncDemoController.class);

    private final EmailService emailService;
    private final EmailProducer emailProducer;
    private final RedisBroker redis;

    public AsyncDemoController(EmailService emailService, EmailProducer emailProducer, RedisBroker redis) {
        this.emailService = emailService;
        this.emailProducer = emailProducer;
        this.redis = redis;
    }

    private void processOrder() throws InterruptedException {
        log.info("Bắt đầu đặt hàng | Request Thread: {}", Thread.currentThread().getName());
        Thread.sleep(1000); // Mô phỏng xử lý và lưu đơn hàng
        log.info("Lưu đơn hàng thành công");
    }

    @PostMapping("/order-sync")
    public Map<String, Object> orderSync() throws InterruptedException {
        long start = System.currentTimeMillis();
        processOrder();
        emailService.sendEmail("khach-hang@example.com", "Xác nhận đơn hàng");
        log.info("Trả Response cho Client");
        return Map.of("message", "Đặt hàng thành công (đồng bộ)", "elapsedMs", System.currentTimeMillis() - start);
    }

    @PostMapping("/order-async")
    public Map<String, Object> orderAsync() throws InterruptedException {
        long start = System.currentTimeMillis();
        processOrder();
        emailService.sendEmailAsync("khach-hang@example.com", "Xác nhận đơn hàng");
        log.info("Trả Response cho Client");
        return Map.of("message", "Đặt hàng thành công (@Async)", "elapsedMs", System.currentTimeMillis() - start);
    }

    @PostMapping("/order")
    public Map<String, Object> orderWithBroker() throws InterruptedException {
        long start = System.currentTimeMillis();
        processOrder();
        // emailService.sendEmail(...); // thay bằng gửi Message qua Redis Streams
        String id = emailProducer.sendText("Gửi Email xác nhận đơn hàng");
        log.info("Trả Response cho Client");
        return Map.of("message", "Đặt hàng thành công (Redis Streams)", "messageId", id,
                "elapsedMs", System.currentTimeMillis() - start);
    }

    @PostMapping("/email")
    public ResponseEntity<Map<String, Object>> sendJson(@Valid @RequestBody EmailMessage request) {
        String id = emailProducer.sendJson(request);
        return ResponseEntity.accepted().body(Map.of(
                "message", "Đã đưa yêu cầu gửi Email (JSON) vào Redis Stream",
                "messageId", id,
                "payload", request));
    }

    @GetMapping("/queues")
    public Map<String, Object> queues() {
        return redis.queueStats();
    }
}
