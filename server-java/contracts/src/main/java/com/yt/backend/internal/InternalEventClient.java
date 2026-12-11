package com.yt.backend.internal;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.common.ApiException;
import com.yt.backend.dto.video.VideoDto;
import com.yt.backend.dto.video.VideoListResponse;
import com.yt.backend.redis.RedisBroker;
import com.yt.backend.redis.RedisQueues;
import com.yt.backend.websocket.AdminEvent;
import com.yt.backend.websocket.RealtimeEvent;
import com.yt.backend.websocket.UserEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Inter-service client: giao tiếp đồng bộ bằng Spring RestClient (Lab 03) và bất đồng bộ qua Redis Streams (Lab 04).
 * Enables true Database-per-Service isolation across PostgreSQL and MongoDB microservices without Feign/Netty RAM bloat.
 */
@Component
public class InternalEventClient {

    private static final Logger log = LoggerFactory.getLogger(InternalEventClient.class);

    public record UserSummary(String id, String username, String avatar, String email) {}
    public record VideoMeta(String id, String title, String slug, String userId, Integer status) {}

    /** RestClient cho các lời gọi đồng bộ giữa Microservices (timeout đọc 10s). */
    private final RestClient rest = buildRestClient(Duration.ofSeconds(3), Duration.ofSeconds(10));
    /** RestClient timeout ngắn cho health-check và lời gọi "fire-and-forget". */
    private final RestClient fastRest = buildRestClient(Duration.ofSeconds(2), Duration.ofSeconds(4));

    private record Resp(int statusCode, String body) {}

    private static RestClient buildRestClient(Duration connect, Duration read) {
        // JDK HttpClient hỗ trợ đủ GET/POST/PUT/PATCH/DELETE (HttpURLConnection không hỗ trợ PATCH)
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                java.net.http.HttpClient.newBuilder().connectTimeout(connect).build());
        factory.setReadTimeout(read);
        return RestClient.builder().requestFactory(factory).build();
    }

    /**
     * Gửi request bằng RestClient, trả về status + body (không ném lỗi theo HTTP status để caller tự xử lý).
     * payload là String được gửi nguyên văn như JSON, các object khác được serialize bằng Jackson.
     */
    private Resp call(RestClient client, HttpMethod method, String url, Object payload, boolean internal) throws Exception {
        RestClient.RequestBodySpec spec = client.method(method).uri(URI.create(url));
        if (internal) {
            spec.header(InternalSecurity.HEADER, internalSecret);
        }
        if (payload != null) {
            String json = payload instanceof String str ? str : mapper.writeValueAsString(payload);
            spec.contentType(MediaType.APPLICATION_JSON).body(json);
        }
        return spec.exchange((req, res) -> new Resp(res.getStatusCode().value(),
                StreamUtils.copyToString(res.getBody(), StandardCharsets.UTF_8)), true);
    }

    private final ObjectMapper mapper;
    private final RedisBroker redis;
    private final String internalSecret;
    private final String authUserUrl;
    private final String videoUrl;
    private final String paymentUrl;
    private final String adminUrl;
    private final String liveUrl;
    private final String mediaUrl;

    public InternalEventClient(
            ObjectMapper mapper,
            RedisBroker redis,
            @Value("${app.internal.secret:yt-microservices-internal-secret-2026}") String internalSecret,
            @Value("${app.services.auth-user-url:http://auth-user-service:8081}") String authUserUrl,
            @Value("${app.services.video-url:http://video-service:8082}") String videoUrl,
            @Value("${app.services.payment-url:http://payment-service:8083}") String paymentUrl,
            @Value("${app.services.admin-url:http://admin-service:8084}") String adminUrl,
            @Value("${app.services.live-url:http://live-service:8085}") String liveUrl,
            @Value("${app.services.media-url:http://media-service:8086}") String mediaUrl) {
        this.mapper = mapper;
        this.redis = redis;
        this.internalSecret = internalSecret;
        this.authUserUrl = stripTrailingSlash(authUserUrl);
        this.videoUrl = stripTrailingSlash(videoUrl);
        this.paymentUrl = stripTrailingSlash(paymentUrl);
        this.adminUrl = stripTrailingSlash(adminUrl);
        this.liveUrl = stripTrailingSlash(liveUrl);
        this.mediaUrl = stripTrailingSlash(mediaUrl);
    }

    private static String stripTrailingSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    // ================= Async Realtime & Notification Events =================

    public void publishAdminEvent(AdminEvent event) {
        if (event == null) return;
        postAsync(adminUrl + "/internal/admin/event", event);
    }

    public void broadcastVideoEvent(String videoId, RealtimeEvent event) {
        if (videoId == null || event == null) return;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("videoId", videoId);
        body.put("event", event);
        postAsync(videoUrl + "/internal/realtime/broadcast", body);
    }

    public void sendUserEvent(String userId, UserEvent event) {
        if (userId == null || event == null) return;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("event", event);
        postAsync(videoUrl + "/internal/realtime/user", body);
    }

    public void closeUserSockets(String userId) {
        if (userId == null) return;
        postAsync(videoUrl + "/internal/realtime/close-user", Map.of("userId", userId));
    }

    public void syncBanAcrossServices(String userId, Long untilEpochMs) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId);
        payload.put("untilEpochMs", untilEpochMs);
        if (publishRedis(RedisQueues.CHANNEL_BAN_SYNC, payload)) {
            return;
        }
        for (String base : List.of(authUserUrl, videoUrl, paymentUrl, liveUrl)) {
            postAsync(base + "/internal/ban-sync", payload);
        }
    }

    public void sendNotification(String userId, String title, String content, String link) {
        sendNotification(null, userId, title, content, link);
    }

    /** Gửi thông báo với eventId cố định: gửi lại nhiều lần thì Consumer chỉ tạo 1 thông báo. */
    public void sendNotification(String eventId, String userId, String title, String content, String link) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("title", title);
        body.put("content", content);
        body.put("link", link == null ? "" : link);
        if (enqueueRedis(RedisQueues.STREAM_NOTIFICATIONS, 5000, "send", body, eventId)) {
            return;
        }
        postAsync(authUserUrl + "/internal/notifications/send", body);
    }

    public void sendBulkNotifications(List<String> userIds, String title, String content, String link) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userIds", userIds);
        body.put("title", title);
        body.put("content", content);
        body.put("link", link == null ? "" : link);
        if (enqueueRedis(RedisQueues.STREAM_NOTIFICATIONS, 5000, "bulk", body)) {
            return;
        }
        postAsync(authUserUrl + "/internal/notifications/bulk", body);
    }

    public void notifyNewVideo(String videoTitle, String uploaderId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("videoTitle", videoTitle);
        body.put("uploaderId", uploaderId);
        if (enqueueRedis(RedisQueues.STREAM_NOTIFICATIONS, 5000, "video", body)) {
            return;
        }
        postAsync(authUserUrl + "/internal/notifications/video", body);
    }

    public void notifyLiveStarted(String streamId, String title, String hostId, String hostName) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("streamId", streamId);
        body.put("title", title);
        body.put("hostId", hostId);
        body.put("hostName", hostName);
        if (enqueueRedis(RedisQueues.STREAM_NOTIFICATIONS, 5000, "live", body)) {
            return;
        }
        postAsync(authUserUrl + "/internal/notifications/live", body);
    }

    public void dispatchSuperThanksComment(String videoId, String userId, String text, long amount, String orderId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("videoId", videoId);
        body.put("userId", userId);
        body.put("text", text == null ? "" : text);
        body.put("amount", amount);
        body.put("orderId", orderId);
        // eventId theo orderId: một đơn chỉ tạo đúng 1 bình luận Super Thanks dù Message bị gửi lại
        if (enqueueRedis(RedisQueues.STREAM_SUPER_THANKS, 2000, "super_thanks", body, "super_thanks:" + orderId)) {
            return;
        }
        postSync(videoUrl + "/internal/comments/super-thanks", body);
    }

    public void enqueueVideoCompression(String videoId, String src, String group, String preset) {
        if (videoId == null || src == null || !src.startsWith("/video/")) return;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("videoId", videoId);
        body.put("src", src);
        body.put("group", group == null ? "main" : group);
        body.put("preset", preset == null || preset.isBlank() ? "balanced" : preset);
        if (enqueueRedis(RedisQueues.STREAM_MEDIA_TRANSCODE, 1000, "transcode", body)) {
            return;
        }
        postAsync(mediaUrl + "/internal/compress", body);
    }

    private boolean enqueueRedis(String stream, long maxLen, String type, Map<String, Object> payload) {
        return enqueueRedis(stream, maxLen, type, payload, null);
    }

    /**
     * Producer: ghi Message JSON vào Redis Stream. eventId dùng để Consumer chống xử lý trùng lặp
     * (cùng eventId chỉ được xử lý 1 lần); null thì sinh ngẫu nhiên.
     */
    private boolean enqueueRedis(String stream, long maxLen, String type, Map<String, Object> payload, String eventId) {
        if (redis == null || !redis.isEnabled()) return false;
        try {
            String json = mapper.writeValueAsString(payload);
            String evId = eventId == null || eventId.isBlank() ? type + ":" + UUID.randomUUID() : eventId;
            String id = redis.xadd(stream, maxLen, Map.of("type", type, "eventId", evId, "payload", json));
            return id != null;
        } catch (Exception e) {
            log.warn("[redis] Enqueue {} failed, falling back to HTTP: {}", stream, e.getMessage());
            return false;
        }
    }

    private boolean publishRedis(String channel, Map<String, Object> payload) {
        if (redis == null || !redis.isEnabled()) return false;
        try {
            return redis.publish(channel, mapper.writeValueAsString(payload));
        } catch (Exception e) {
            log.warn("[redis] Publish {} failed, falling back to HTTP: {}", channel, e.getMessage());
            return false;
        }
    }

    // ================= Cross-Service Data Lookups (Database-per-Service) =================

    /** Fetch user summaries by IDs from auth-user-service */
    public Map<String, UserSummary> fetchUsersByIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        List<String> clean = ids.stream().filter(Objects::nonNull).filter(s -> !s.isBlank()).distinct().toList();
        if (clean.isEmpty()) return Map.of();
        Map<String, UserSummary> res = postAndRead(
                authUserUrl + "/internal/users/batch",
                Map.of("ids", clean),
                new TypeReference<Map<String, UserSummary>>() {});
        return res == null ? Map.of() : res;
    }

    public UserSummary fetchUserById(String userId) {
        if (userId == null || userId.isBlank()) return null;
        return fetchUsersByIds(List.of(userId)).get(userId);
    }

    public UserSummary fetchUserByEmail(String email) {
        if (email == null || email.isBlank()) return null;
        return getAndRead(authUserUrl + "/internal/users/by-email?email=" + enc(email),
                new TypeReference<UserSummary>() {});
    }

    public List<String> searchUserIds(String q) {
        if (q == null || q.isBlank()) return List.of();
        List<String> res = getAndRead(authUserUrl + "/internal/users/search?q=" + enc(q),
                new TypeReference<List<String>>() {});
        return res == null ? List.of() : res;
    }

    public Map<String, Long> fetchBannedUsers() {
        Map<String, Long> res = getAndRead(authUserUrl + "/internal/users/banned",
                new TypeReference<Map<String, Long>>() {});
        return res == null ? Map.of() : res;
    }

    public List<String> fetchBlockedUserIds(String userId) {
        if (userId == null || userId.isBlank()) return List.of();
        List<String> res = getAndRead(authUserUrl + "/internal/users/" + enc(userId) + "/blocked-ids",
                new TypeReference<List<String>>() {});
        return res == null ? List.of() : res;
    }

    public void ensureUserLibrary(String userId, String username) {
        if (userId == null || userId.isBlank()) return;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("username", username == null ? "" : username);
        postAsync(videoUrl + "/internal/videos/libraries/ensure", body);
    }

    // ================= Strict Internal RPC Helpers (for Admin Orchestration) =================

    public <T> T authGet(String path, TypeReference<T> type) {
        return sendStrict("GET", authUserUrl + path, null, type);
    }

    public <T> T authPost(String path, Object body, TypeReference<T> type) {
        return sendStrict("POST", authUserUrl + path, body, type);
    }

    public <T> T authPatch(String path, Object body, TypeReference<T> type) {
        return sendStrict("PATCH", authUserUrl + path, body, type);
    }

    public <T> T authDelete(String path, TypeReference<T> type) {
        return sendStrict("DELETE", authUserUrl + path, null, type);
    }

    public <T> T videoGet(String path, TypeReference<T> type) {
        return sendStrict("GET", videoUrl + path, null, type);
    }

    public <T> T videoPost(String path, Object body, TypeReference<T> type) {
        return sendStrict("POST", videoUrl + path, body, type);
    }

    public <T> T videoPatch(String path, Object body, TypeReference<T> type) {
        return sendStrict("PATCH", videoUrl + path, body, type);
    }

    public <T> T videoDelete(String path, TypeReference<T> type) {
        return sendStrict("DELETE", videoUrl + path, null, type);
    }

    public static String q(String s) {
        return enc(s);
    }

    private <T> T sendStrict(String method, String url, Object payload, TypeReference<T> type) {
        try {
            Object body = payload;
            if (body == null && ("POST".equals(method) || "PATCH".equals(method) || "PUT".equals(method))) {
                body = "{}";
            }
            Resp res = call(rest, HttpMethod.valueOf(method), url, body, true);
            if (res.statusCode() >= 400) {
                String msg = "Lỗi dịch vụ nội bộ (" + res.statusCode() + ")";
                try {
                    if (res.body() != null && !res.body().isBlank()) {
                        JsonNode err = mapper.readTree(res.body());
                        if (err.has("message") && !err.get("message").asText("").isBlank()) {
                            msg = err.get("message").asText();
                        }
                    }
                } catch (Exception ignored) {}
                throw new ApiException(res.statusCode(), msg);
            }
            if (type == null || res.body() == null || res.body().isBlank()) return null;
            return mapper.readValue(res.body(), type);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[internal] {} {} failed: {}", method, url, e.getMessage());
            throw new ApiException(502, "Không kết nối được dịch vụ nội bộ");
        }
    }

    /** Fetch video metadata by IDs from video-service */
    public Map<String, VideoMeta> fetchVideosByIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        List<String> clean = ids.stream().filter(Objects::nonNull).filter(s -> !s.isBlank()).distinct().toList();
        if (clean.isEmpty()) return Map.of();
        Map<String, VideoMeta> res = postAndRead(
                videoUrl + "/internal/videos/batch-meta",
                Map.of("ids", clean),
                new TypeReference<Map<String, VideoMeta>>() {});
        return res == null ? Map.of() : res;
    }

    public VideoMeta fetchVideoById(String videoId) {
        if (videoId == null || videoId.isBlank()) return null;
        return fetchVideosByIds(List.of(videoId)).get(videoId);
    }

    // ================= Membership Queries -> payment-service (PostgreSQL) =================

    public boolean checkIsMember(String userId, String channelId) {
        if (userId == null || channelId == null) return false;
        Map<String, Object> res = getAndRead(
                paymentUrl + "/internal/membership/is-member?userId=" + enc(userId) + "&channelId=" + enc(channelId),
                new TypeReference<Map<String, Object>>() {});
        return res != null && Boolean.TRUE.equals(res.get("member"));
    }

    public boolean checkHasActiveTier(String channelId) {
        if (channelId == null) return false;
        Map<String, Object> res = getAndRead(
                paymentUrl + "/internal/membership/has-active-tier?channelId=" + enc(channelId),
                new TypeReference<Map<String, Object>>() {});
        return res != null && Boolean.TRUE.equals(res.get("hasActiveTier"));
    }

    public Map<String, String> fetchActiveTierNames(String channelId, Collection<String> userIds) {
        if (channelId == null || userIds == null || userIds.isEmpty()) return Map.of();
        List<String> clean = userIds.stream().filter(Objects::nonNull).distinct().toList();
        Map<String, String> res = postAndRead(
                paymentUrl + "/internal/membership/active-tier-names",
                Map.of("channelId", channelId, "userIds", clean),
                new TypeReference<Map<String, String>>() {});
        return res == null ? Map.of() : res;
    }

    public void deleteUserMemberships(String userId) {
        if (userId == null || userId.isBlank()) return;
        CompletableFuture.runAsync(() -> {
            try {
                call(fastRest, HttpMethod.DELETE, paymentUrl + "/internal/membership/user/" + enc(userId), null, true);
            } catch (Exception e) {
                log.warn("[internal] DELETE membership user {} failed: {}", userId, e.getMessage());
            }
        });
    }

    // ================= Public & Health Helpers =================

    public List<VideoDto> fetchUserVideos(String userId) {
        if (userId == null || userId.isBlank()) return List.of();
        try {
            Resp res = call(fastRest, HttpMethod.GET, videoUrl + "/api/videos/user/" + userId, null, false);
            if (res.statusCode() == 200) {
                VideoListResponse body = mapper.readValue(res.body(), VideoListResponse.class);
                return body != null && body.videos() != null ? body.videos() : List.of();
            }
        } catch (Exception e) {
            log.warn("[internal] GET user videos failed for {}: {}", userId, e.getMessage());
        }
        return List.of();
    }

    public Map<String, Object> fetchServiceHealth(String name, String baseUrl) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("service", name);
        result.put("url", baseUrl);
        try {
            Resp res = call(fastRest, HttpMethod.GET, baseUrl + "/health", null, false);
            if (res.statusCode() == 200) {
                @SuppressWarnings("unchecked")
                Map<String, Object> data = mapper.readValue(res.body(), Map.class);
                result.putAll(data);
                result.put("status", "UP");
                return result;
            }
            result.put("status", "DEGRADED");
            result.put("httpStatus", res.statusCode());
        } catch (Exception e) {
            result.put("status", "DOWN");
            result.put("error", e.getMessage());
        }
        return result;
    }

    public List<Map<String, Object>> clusterHealth() {
        return List.of(
                fetchServiceHealth("auth-user-service", authUserUrl),
                fetchServiceHealth("video-service", videoUrl),
                fetchServiceHealth("payment-service", paymentUrl),
                fetchServiceHealth("admin-service", adminUrl),
                fetchServiceHealth("live-service", liveUrl),
                fetchServiceHealth("media-service", mediaUrl)
        );
    }

    // ================= Low-level HTTP Helpers =================

    private void postAsync(String url, Object payload) {
        CompletableFuture.runAsync(() -> postSync(url, payload));
    }

    private void postSync(String url, Object payload) {
        try {
            Resp res = call(fastRest, HttpMethod.POST, url, payload, true);
            if (res.statusCode() >= 400) {
                log.warn("[internal] POST {} returned {}: {}", url, res.statusCode(), res.body());
            }
        } catch (Exception e) {
            log.warn("[internal] POST {} failed: {}", url, e.getMessage());
        }
    }

    private <T> T postAndRead(String url, Object payload, TypeReference<T> type) {
        try {
            Resp res = call(fastRest, HttpMethod.POST, url, payload, true);
            if (res.statusCode() == 200 && res.body() != null && !res.body().isBlank()) {
                return mapper.readValue(res.body(), type);
            }
        } catch (Exception e) {
            log.warn("[internal] POST {} failed: {}", url, e.getMessage());
        }
        return null;
    }

    private <T> T getAndRead(String url, TypeReference<T> type) {
        try {
            Resp res = call(fastRest, HttpMethod.GET, url, null, true);
            if (res.statusCode() == 200 && res.body() != null && !res.body().isBlank()) {
                return mapper.readValue(res.body(), type);
            }
        } catch (Exception e) {
            log.warn("[internal] GET {} failed: {}", url, e.getMessage());
        }
        return null;
    }
}
