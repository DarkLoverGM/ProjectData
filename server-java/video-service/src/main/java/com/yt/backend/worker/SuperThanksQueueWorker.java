package com.yt.backend.worker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.dto.comment.CommentDto;
import com.yt.backend.redis.RedisBroker;
import com.yt.backend.redis.RedisQueues;
import com.yt.backend.service.CommentService;
import com.yt.backend.websocket.Realtime;
import com.yt.backend.websocket.RealtimeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Persistent Redis Streams consumer on video-service.
 * Guarantees paid Super Thanks orders from payment-service always create & broadcast the highlighted comment.
 */
@Component
public class SuperThanksQueueWorker {

    private static final Logger log = LoggerFactory.getLogger(SuperThanksQueueWorker.class);

    private final RedisBroker redis;
    private final CommentService commentService;
    private final Realtime realtime;
    private final ObjectMapper mapper;

    public SuperThanksQueueWorker(RedisBroker redis, CommentService commentService, Realtime realtime, ObjectMapper mapper) {
        this.redis = redis;
        this.commentService = commentService;
        this.realtime = realtime;
        this.mapper = mapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!redis.isEnabled()) return;
        String consumer = "video-superthanks-" + ProcessHandle.current().pid();
        redis.startStreamWorker(
                RedisQueues.STREAM_SUPER_THANKS,
                RedisQueues.GROUP_SUPER_THANKS,
                consumer,
                RedisQueues.STREAM_SUPER_THANKS_DLQ,
                5,
                (entryId, fields) -> {
                    String payloadJson = fields.get("payload");
                    if (payloadJson == null || payloadJson.isBlank()) {
                        throw new IllegalArgumentException("Message Super Thanks thiếu payload");
                    }
                    JsonNode p = mapper.readTree(payloadJson);
                    String videoId = text(p, "videoId");
                    String userId = text(p, "userId");
                    String text = text(p, "text");
                    long amount = p.has("amount") ? p.get("amount").asLong(0) : 0;
                    String orderId = text(p, "orderId");
                    if (videoId == null || userId == null || orderId == null || amount <= 0) {
                        // Message không hợp lệ -> RedisBroker chuyển vào Dead Letter Stream
                        throw new IllegalArgumentException("Message Super Thanks không hợp lệ (thiếu videoId/userId/orderId hoặc amount <= 0)");
                    }
                    CommentDto comment = commentService.postSuperThanks(videoId, userId, text == null ? "" : text, amount, orderId);
                    realtime.broadcast(videoId, new RealtimeEvent.CommentNew(videoId, comment));
                    log.info("[super-thanks-worker] Posted Super Thanks comment {} for order {}", comment.id(), orderId);
                });
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }
}
