package com.yt.backend.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.redis.RedisBroker;
import com.yt.backend.redis.RedisQueues;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Lab 04 - Consumer: lắng nghe Stream stream:demo:email (Consumer Group cg-payment-email),
 * nhận Message String / JSON rồi gọi EmailService. Message lỗi được chuyển vào stream:demo:email:dlq.
 * Xử lý tuần tự 1 Message mỗi lần (tương đương prefetch=1, concurrency=1 của RabbitMQ).
 */
@Component
public class EmailConsumer {

    private static final Logger log = LoggerFactory.getLogger(EmailConsumer.class);

    private final RedisBroker redis;
    private final EmailService emailService;
    private final ObjectMapper mapper;

    public EmailConsumer(RedisBroker redis, EmailService emailService, ObjectMapper mapper) {
        this.redis = redis;
        this.emailService = emailService;
        this.mapper = mapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        redis.startStreamWorker(
                RedisQueues.STREAM_DEMO_EMAIL,
                RedisQueues.GROUP_DEMO_EMAIL,
                "payment-email-worker",
                RedisQueues.STREAM_DEMO_EMAIL_DLQ,
                1,
                (entryId, fields) -> {
                    String type = fields.getOrDefault("type", "text");
                    String payload = fields.get("payload");
                    log.info("Consumer - Nhận Message {} id={} | Consumer Thread: {}", type, entryId,
                            Thread.currentThread().getName());
                    if (payload == null || payload.isBlank()) {
                        throw new IllegalArgumentException("Message rỗng");
                    }
                    if ("json".equals(type)) {
                        EmailMessage msg = mapper.readValue(payload, EmailMessage.class);
                        if (msg.to() == null || !msg.to().contains("@")) {
                            throw new IllegalArgumentException("Email người nhận không hợp lệ: " + msg.to());
                        }
                        log.info("Consumer - JSON: to={}, subject={}, orderId={}", msg.to(), msg.subject(), msg.orderId());
                        emailService.sendEmail(msg.to(), msg.subject());
                    } else {
                        log.info("Consumer - String: {}", payload);
                        emailService.sendEmail("khach-hang@example.com", payload);
                    }
                });
    }
}
