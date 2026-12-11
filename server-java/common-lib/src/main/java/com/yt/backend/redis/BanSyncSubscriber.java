package com.yt.backend.redis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.auth.BanList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * Real-time Redis Pub/Sub subscriber active on every microservice.
 * Receives `channel:ban-sync` fanout broadcasts and updates the local in-memory BanList immediately.
 */
@Component
public class BanSyncSubscriber {

    private static final Logger log = LoggerFactory.getLogger(BanSyncSubscriber.class);

    private final RedisBroker redis;
    private final BanList banList;
    private final ObjectMapper mapper;

    public BanSyncSubscriber(RedisBroker redis, BanList banList, ObjectMapper mapper) {
        this.redis = redis;
        this.banList = banList;
        this.mapper = mapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!redis.isEnabled()) return;
        redis.subscribe(RedisQueues.CHANNEL_BAN_SYNC, msg -> {
            try {
                JsonNode node = mapper.readTree(msg);
                String userId = node.has("userId") && !node.get("userId").isNull() ? node.get("userId").asText() : null;
                if (userId == null || userId.isBlank()) return;
                JsonNode untilNode = node.get("untilEpochMs");
                if (untilNode == null || untilNode.isNull()) {
                    banList.clear(userId);
                    log.debug("[ban-sync] Cleared ban for user {}", userId);
                } else {
                    banList.set(userId, new Date(untilNode.asLong()));
                    log.debug("[ban-sync] Applied ban for user {} until {}", userId, untilNode.asLong());
                }
            } catch (Exception e) {
                log.warn("[ban-sync] Invalid Pub/Sub message: {}", e.getMessage());
            }
        });
    }
}
