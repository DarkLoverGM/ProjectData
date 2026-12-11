package com.yt.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.common.FirebaseCredentials;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Push notification qua Firebase Cloud Messaging (FCM HTTP v1), luu token o PostgreSQL `auth_db` */
@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    private static final int CONCURRENCY = 100;

    private final JdbcClient jdbc;
    private final FirebaseCredentials firebase;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public PushService(JdbcClient jdbc, FirebaseCredentials firebase, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.firebase = firebase;
        this.mapper = mapper;
        if (!firebase.isConfigured()) log.warn("[push] Thiếu service account Firebase -> không gửi push notification");
    }

    public void saveToken(String userId, String token) {
        jdbc.sql("""
                INSERT INTO push_tokens (token, user_id, updated_at)
                VALUES (?, ?, NOW())
                ON CONFLICT (token) DO UPDATE SET user_id = EXCLUDED.user_id, updated_at = NOW()
                """)
                .params(token, userId)
                .update();
    }

    public void removeToken(String token) {
        jdbc.sql("DELETE FROM push_tokens WHERE token = ?").param(token).update();
    }

    public void sendPush(Collection<?> userIds, String title, String body, String link) {
        if (!firebase.isConfigured() || userIds == null || userIds.isEmpty()) return;
        List<String> ids = userIds.stream().map(String::valueOf).toList();
        Map<String, String> data = Map.of(
                "title", title == null ? "" : title,
                "body", body == null ? "" : body,
                "link", link == null || link.isEmpty() ? "/" : link);
        CompletableFuture.runAsync(() -> {
            try {
                deliver(ids, data);
            } catch (Exception e) {
                log.error("[push] Lỗi gửi push", e);
            }
        });
    }

    public void sendPush(Collection<?> userIds, String title, String body) {
        sendPush(userIds, title, body, "/");
    }

    private void deliver(List<String> userIds, Map<String, String> data) throws Exception {
        if (userIds.isEmpty()) return;
        List<String> targets = jdbc.sql("SELECT DISTINCT token FROM push_tokens WHERE user_id IN (:ids)")
                .param("ids", userIds)
                .query(String.class)
                .list();
        if (targets.isEmpty()) return;

        URI url = URI.create("https://fcm.googleapis.com/v1/projects/" + firebase.projectId() + "/messages:send");
        String accessToken = firebase.accessToken();
        List<String> dead = new ArrayList<>();
        for (int i = 0; i < targets.size(); i += CONCURRENCY) {
            List<String> chunk = targets.subList(i, Math.min(i + CONCURRENCY, targets.size()));
            List<CompletableFuture<HttpResponse<String>>> sends = new ArrayList<>();
            for (String token : chunk) {
                String message = mapper.writeValueAsString(Map.of("message", Map.of(
                        "token", token,
                        "data", data,
                        "webpush", Map.of("headers", Map.of("Urgency", "high")))));
                sends.add(http.sendAsync(HttpRequest.newBuilder(url)
                        .timeout(Duration.ofSeconds(30))
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(message)).build(),
                        HttpResponse.BodyHandlers.ofString()));
            }
            for (int j = 0; j < sends.size(); j++) {
                try {
                    HttpResponse<String> res = sends.get(j).join();
                    if (res.statusCode() / 100 == 2) continue;
                    if (isDeadToken(res)) dead.add(chunk.get(j));
                    else log.warn("[push] FCM {}: {}", res.statusCode(), res.body());
                } catch (Exception e) {
                    log.warn("[push] Không gửi được tới 1 thiết bị: {}", e.getMessage());
                }
            }
        }
        if (!dead.isEmpty()) {
            jdbc.sql("DELETE FROM push_tokens WHERE token IN (:tokens)").param("tokens", dead).update();
        }
    }

    private static boolean isDeadToken(HttpResponse<String> res) {
        String body = res.body() == null ? "" : res.body();
        return res.statusCode() == 404 || body.contains("UNREGISTERED")
                || (res.statusCode() == 400 && body.contains("registration token"));
    }
}
