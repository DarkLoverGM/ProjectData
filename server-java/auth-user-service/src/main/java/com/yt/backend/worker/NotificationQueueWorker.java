package com.yt.backend.worker;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.redis.RedisBroker;
import com.yt.backend.redis.RedisQueues;
import com.yt.backend.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Persistent Redis Streams consumer on auth-user-service.
 * Processes single, bulk, new-video, and live-started notifications asynchronously with ACK + DLQ.
 */
@Component
public class NotificationQueueWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationQueueWorker.class);

    private final RedisBroker redis;
    private final NotificationService notifications;
    private final ObjectMapper mapper;

    public NotificationQueueWorker(RedisBroker redis, NotificationService notifications, ObjectMapper mapper) {
        this.redis = redis;
        this.notifications = notifications;
        this.mapper = mapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!redis.isEnabled()) return;
        String consumer = "auth-worker-" + ProcessHandle.current().pid();
        redis.startStreamWorker(
                RedisQueues.STREAM_NOTIFICATIONS,
                RedisQueues.GROUP_NOTIFICATIONS,
                consumer,
                RedisQueues.STREAM_NOTIFICATIONS_DLQ,
                10,
                (entryId, fields) -> {
                    String type = fields.getOrDefault("type", "send");
                    String payloadJson = fields.get("payload");
                    if (payloadJson == null || payloadJson.isBlank()) {
                        throw new IllegalArgumentException("Message thông báo thiếu payload");
                    }
                    JsonNode p = mapper.readTree(payloadJson);
                    switch (type) {
                        case "send" -> {
                            String link = text(p, "link");
                            notifications.send(text(p, "userId"), text(p, "title"), text(p, "content"),
                                    link == null || link.isBlank() ? null : link);
                        }
                        case "bulk" -> {
                            List<String> ids = mapper.convertValue(p.get("userIds"), new TypeReference<List<String>>() {});
                            String link = text(p, "link");
                            if (ids != null && !ids.isEmpty()) {
                                notifications.sendMany(ids, text(p, "title"), text(p, "content"),
                                        link == null || link.isBlank() ? null : link);
                            }
                        }
                        case "video" -> notifications.sendNotificationVideo(text(p, "videoTitle"), text(p, "uploaderId"));
                        case "live" -> notifications.sendNotificationLive(
                                text(p, "streamId"), text(p, "title"), text(p, "hostId"), text(p, "hostName"));
                        default -> throw new IllegalArgumentException("Loại thông báo không hợp lệ: " + type);
                    }
                });
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }
}
