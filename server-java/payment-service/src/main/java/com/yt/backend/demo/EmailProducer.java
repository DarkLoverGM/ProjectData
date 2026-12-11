package com.yt.backend.demo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.common.ApiException;
import com.yt.backend.redis.RedisBroker;
import com.yt.backend.redis.RedisQueues;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Lab 04 - Producer: gửi Message dạng String hoặc JSON vào Redis Stream (thay cho RabbitMQ email.queue).
 */
@Component
public class EmailProducer {

    private static final Logger log = LoggerFactory.getLogger(EmailProducer.class);

    private final RedisBroker redis;
    private final ObjectMapper mapper;

    public EmailProducer(RedisBroker redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    /** Message dạng String. */
    public String sendText(String message) {
        return send("text", message);
    }

    /** Message dạng JSON (Record DTO được chuyển thành JSON bằng Jackson). */
    public String sendJson(EmailMessage message) {
        try {
            return send("json", mapper.writeValueAsString(message));
        } catch (JsonProcessingException e) {
            throw new ApiException(400, "Không thể chuyển Message sang JSON");
        }
    }

    private String send(String type, String payload) {
        if (!redis.isEnabled()) {
            throw new ApiException(503, "Redis đang tắt (REDIS_ENABLED=false)");
        }
        String id = redis.xadd(RedisQueues.STREAM_DEMO_EMAIL, 1000,
                Map.of("type", type, "eventId", "email:" + UUID.randomUUID(), "payload", payload));
        if (id == null) {
            throw new ApiException(503, "Không gửi được Message tới Redis");
        }
        log.info("Producer - Đã gửi Message {} vào {} (id={})", type, RedisQueues.STREAM_DEMO_EMAIL, id);
        return id;
    }
}
