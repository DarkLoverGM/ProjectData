package com.yt.backend.redis;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import redis.clients.jedis.*;
import redis.clients.jedis.params.XAddParams;
import redis.clients.jedis.params.XReadGroupParams;
import redis.clients.jedis.resps.StreamEntry;
import redis.clients.jedis.resps.StreamPendingSummary;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Ultra-lightweight Redis Streams & Pub/Sub broker built on pure blocking Jedis
 * (zero Netty / Reactor / Spring Data Redis Metaspace bloat — tailored for 200MB JVM containers).
 */
@Component
public class RedisBroker {

    private static final Logger log = LoggerFactory.getLogger(RedisBroker.class);
    private static final long PROCESSED_TTL_SECONDS = 7 * 24 * 3600L;

    private final boolean enabled;
    /** false: không khởi động Consumer, Message nằm chờ trong Stream (kiểm thử Consumer ngừng hoạt động). */
    private final boolean consumersEnabled;
    private final String host;
    private final int port;
    private final String password;
    private final JedisPool pool;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final List<Thread> workers = new CopyOnWriteArrayList<>();
    private final List<JedisPubSub> activeSubs = new CopyOnWriteArrayList<>();

    public RedisBroker(
            @Value("${app.redis.enabled:${REDIS_ENABLED:true}}") boolean enabled,
            @Value("${app.redis.host:${REDIS_HOST:redis}}") String host,
            @Value("${app.redis.port:${REDIS_PORT:6379}}") int port,
            @Value("${app.redis.password:${REDIS_PASSWORD:}}") String password,
            @Value("${app.redis.consumers-enabled:${REDIS_CONSUMERS_ENABLED:true}}") boolean consumersEnabled) {
        this.enabled = enabled && host != null && !host.isBlank();
        this.consumersEnabled = consumersEnabled;
        this.host = host;
        this.port = port;
        this.password = password == null || password.isBlank() ? null : password;

        if (this.enabled) {
            JedisPoolConfig cfg = new JedisPoolConfig();
            cfg.setMaxTotal(4);
            cfg.setMaxIdle(2);
            cfg.setMinIdle(0);
            cfg.setMaxWait(Duration.ofSeconds(3));
            cfg.setTestOnBorrow(false);
            this.pool = this.password == null
                    ? new JedisPool(cfg, this.host, this.port, 3000)
                    : new JedisPool(cfg, this.host, this.port, 3000, this.password);
        } else {
            this.pool = null;
        }
    }

    public boolean isEnabled() {
        return enabled && pool != null;
    }

    public boolean ping() {
        if (!isEnabled()) return false;
        try (Jedis j = pool.getResource()) {
            return "PONG".equalsIgnoreCase(j.ping());
        } catch (Exception e) {
            return false;
        }
    }

    /** Push an event into a Redis Stream with approximate MAXLEN trimming to cap memory strictly. */
    public String xadd(String stream, long maxLen, Map<String, String> fields) {
        if (!isEnabled()) return null;
        try (Jedis j = pool.getResource()) {
            StreamEntryID id = j.xadd(stream, XAddParams.xAddParams().maxLen(maxLen).approximateTrimming(), fields);
            return id == null ? null : id.toString();
        } catch (Exception e) {
            log.warn("[redis] XADD {} failed: {}", stream, e.getMessage());
            return null;
        }
    }

    /** Publish a real-time fanout event over Redis Pub/Sub. */
    public boolean publish(String channel, String payload) {
        if (!isEnabled()) return false;
        try (Jedis j = pool.getResource()) {
            j.publish(channel, payload);
            return true;
        } catch (Exception e) {
            log.warn("[redis] PUBLISH {} failed: {}", channel, e.getMessage());
            return false;
        }
    }

    /** Ensure a Consumer Group exists on the stream (MKSTREAM creates stream if absent). */
    public void ensureGroup(String stream, String group) {
        if (!isEnabled()) return;
        try (Jedis j = pool.getResource()) {
            j.xgroupCreate(stream, group, new StreamEntryID("0-0"), true);
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || !msg.contains("BUSYGROUP")) {
                log.warn("[redis] XGROUP CREATE {} {} warning: {}", stream, group, msg);
            }
        }
    }

    @FunctionalInterface
    public interface StreamMessageHandler {
        void handle(String entryId, Map<String, String> fields) throws Exception;
    }

    /**
     * Starts a resilient background Consumer Group worker for a Redis Stream.
     * - Replays unacknowledged pending messages ("0-0") on startup/reconnect.
     * - Blocks cleanly on new messages (">") using a dedicated socket so JedisPool stays free.
     * - ACKs on success; on failure sends the entry + error metadata to dlqStream and ACKs.
     */
    public void startStreamWorker(String stream, String group, String consumer, String dlqStream,
                                  int batchSize, StreamMessageHandler handler) {
        if (!isEnabled()) return;
        if (!consumersEnabled) {
            log.warn("[redis-worker] Consumer {} on stream={} NOT started (REDIS_CONSUMERS_ENABLED=false). Messages stay pending in the stream.",
                    consumer, stream);
            return;
        }
        Thread t = new Thread(() -> {
            log.info("[redis-worker] Starting consumer={} on stream={} group={}", consumer, stream, group);
            boolean checkPending = true;
            while (running.get()) {
                try (Jedis j = openDedicatedSocket(10_000)) {
                    ensureGroupOn(j, stream, group);
                    while (running.get()) {
                        StreamEntryID readFrom = checkPending ? new StreamEntryID("0-0") : StreamEntryID.UNRECEIVED_ENTRY;
                        XReadGroupParams params = XReadGroupParams.xReadGroupParams()
                                .count(batchSize)
                                .block(checkPending ? 0 : 3000);
                        List<Map.Entry<String, List<StreamEntry>>> res =
                                j.xreadGroup(group, consumer, params, Map.of(stream, readFrom));

                        int processed = 0;
                        if (res != null) {
                            for (Map.Entry<String, List<StreamEntry>> streamBatch : res) {
                                List<StreamEntry> entries = streamBatch.getValue();
                                if (entries == null) continue;
                                for (StreamEntry entry : entries) {
                                    processed++;
                                    processEntry(j, stream, group, dlqStream, entry, handler);
                                }
                            }
                        }
                        if (checkPending && processed == 0) {
                            checkPending = false;
                        }
                    }
                } catch (Exception e) {
                    if (!running.get()) break;
                    log.warn("[redis-worker] {} disconnected ({}), retrying in 3s...", consumer, e.getMessage());
                    checkPending = true;
                    sleepQuietly(3000);
                }
            }
            log.info("[redis-worker] Stopped consumer={}", consumer);
        }, "redis-stream-" + consumer);
        t.setDaemon(true);
        workers.add(t);
        t.start();
    }

    private void processEntry(Jedis j, String stream, String group, String dlqStream,
                              StreamEntry entry, StreamMessageHandler handler) {
        String id = entry.getID().toString();
        Map<String, String> fields = entry.getFields() == null ? Map.of() : entry.getFields();
        // Chống xử lý trùng lặp: Message mang eventId chỉ được xử lý thành công 1 lần cho mỗi Consumer Group
        String eventId = fields.get("eventId");
        String processedKey = eventId == null || eventId.isBlank() ? null
                : RedisQueues.PROCESSED_KEY_PREFIX + group + ":" + eventId;
        try {
            if (processedKey != null) {
                String claimed = j.set(processedKey, "1",
                        redis.clients.jedis.params.SetParams.setParams().nx().ex(PROCESSED_TTL_SECONDS));
                if (claimed == null) {
                    log.warn("[redis-worker] Skip duplicate {} id={} eventId={}", stream, id, eventId);
                    j.xack(stream, group, entry.getID());
                    return;
                }
            }
            handler.handle(id, fields);
            j.xack(stream, group, entry.getID());
        } catch (Exception err) {
            if (processedKey != null) {
                try {
                    j.del(processedKey); // xử lý lỗi: cho phép gửi lại Message để xử lý lần nữa
                } catch (Exception ignored) {}
            }
            log.error("[redis-worker] Failed {} id={}: {}", stream, id, err.getMessage());
            if (dlqStream != null && !dlqStream.isBlank()) {
                Map<String, String> dlq = new LinkedHashMap<>(fields);
                dlq.put("original_stream", stream);
                dlq.put("original_id", id);
                dlq.put("error", err.getMessage() == null ? err.getClass().getSimpleName() : err.getMessage());
                try {
                    j.xadd(dlqStream, XAddParams.xAddParams().maxLen(500).approximateTrimming(), dlq);
                } catch (Exception dlqErr) {
                    log.warn("[redis-worker] DLQ write failed: {}", dlqErr.getMessage());
                }
            }
            try {
                j.xack(stream, group, entry.getID());
            } catch (Exception ignored) {}
        }
    }

    /** Subscribes to a Redis Pub/Sub channel on a resilient daemon thread with auto-reconnect. */
    public void subscribe(String channel, Consumer<String> onMessage) {
        if (!isEnabled()) return;
        Thread t = new Thread(() -> {
            while (running.get()) {
                JedisPubSub sub = new JedisPubSub() {
                    @Override
                    public void onMessage(String ch, String message) {
                        try {
                            onMessage.accept(message);
                        } catch (Exception e) {
                            log.warn("[redis-sub] Handler error on {}: {}", ch, e.getMessage());
                        }
                    }
                };
                activeSubs.add(sub);
                try (Jedis j = openDedicatedSocket(0)) {
                    log.info("[redis-sub] Subscribed to {}", channel);
                    j.subscribe(sub, channel);
                } catch (Exception e) {
                    if (!running.get()) break;
                    log.warn("[redis-sub] {} disconnected ({}), reconnecting in 3s...", channel, e.getMessage());
                    sleepQuietly(3000);
                } finally {
                    activeSubs.remove(sub);
                }
            }
        }, "redis-sub-" + channel);
        t.setDaemon(true);
        workers.add(t);
        t.start();
    }

    /** Inspects live Redis Streams lengths, pending counts, DLQ counts, and memory usage for Admin Dashboard. */
    public Map<String, Object> queueStats() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", isEnabled());
        out.put("host", host + ":" + port);
        out.put("consumersEnabled", consumersEnabled);
        if (!isEnabled()) {
            out.put("status", "DISABLED");
            return out;
        }
        try (Jedis j = pool.getResource()) {
            out.put("status", "PONG".equalsIgnoreCase(j.ping()) ? "UP" : "DEGRADED");

            Map<String, Object> streams = new LinkedHashMap<>();
            streams.put("mediaTranscode", inspectStream(j, RedisQueues.STREAM_MEDIA_TRANSCODE, RedisQueues.GROUP_MEDIA, RedisQueues.STREAM_MEDIA_DLQ));
            streams.put("notifications", inspectStream(j, RedisQueues.STREAM_NOTIFICATIONS, RedisQueues.GROUP_NOTIFICATIONS, RedisQueues.STREAM_NOTIFICATIONS_DLQ));
            streams.put("superThanks", inspectStream(j, RedisQueues.STREAM_SUPER_THANKS, RedisQueues.GROUP_SUPER_THANKS, RedisQueues.STREAM_SUPER_THANKS_DLQ));
            streams.put("demoEmail", inspectStream(j, RedisQueues.STREAM_DEMO_EMAIL, RedisQueues.GROUP_DEMO_EMAIL, RedisQueues.STREAM_DEMO_EMAIL_DLQ));
            out.put("streams", streams);
            out.put("pubsubChannels", List.of(RedisQueues.CHANNEL_BAN_SYNC));

            String memInfo = j.info("memory");
            for (String line : memInfo.split("\\r?\\n")) {
                if (line.startsWith("used_memory_human:")) {
                    out.put("usedMemory", line.substring("used_memory_human:".length()).trim());
                } else if (line.startsWith("maxmemory_human:")) {
                    out.put("maxMemory", line.substring("maxmemory_human:".length()).trim());
                }
            }
        } catch (Exception e) {
            out.put("status", "DOWN");
            out.put("error", e.getMessage());
        }
        return out;
    }

    private static Map<String, Object> inspectStream(Jedis j, String stream, String group, String dlq) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stream", stream);
        m.put("group", group);
        m.put("length", j.exists(stream) ? j.xlen(stream) : 0L);
        long pending = 0L;
        if (j.exists(stream)) {
            try {
                StreamPendingSummary summary = j.xpending(stream, group);
                if (summary != null) pending = summary.getTotal();
            } catch (Exception ignored) {}
        }
        m.put("pending", pending);
        m.put("dlqLength", j.exists(dlq) ? j.xlen(dlq) : 0L);
        return m;
    }

    private Jedis openDedicatedSocket(int soTimeoutMs) {
        Jedis j = new Jedis(host, port, 3000, soTimeoutMs);
        if (password != null) j.auth(password);
        return j;
    }

    private static void ensureGroupOn(Jedis j, String stream, String group) {
        try {
            j.xgroupCreate(stream, group, new StreamEntryID("0-0"), true);
        } catch (Exception e) {
            if (e.getMessage() == null || !e.getMessage().contains("BUSYGROUP")) {
                log.warn("[redis] XGROUP CREATE {} {} warning: {}", stream, group, e.getMessage());
            }
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void close() {
        running.set(false);
        for (JedisPubSub sub : activeSubs) {
            try {
                sub.unsubscribe();
            } catch (Exception ignored) {}
        }
        for (Thread t : workers) {
            t.interrupt();
        }
        if (pool != null) {
            pool.close();
        }
    }
}
