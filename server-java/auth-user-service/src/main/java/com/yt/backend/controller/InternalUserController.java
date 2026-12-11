package com.yt.backend.controller;

import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.internal.InternalSecurity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.util.*;

/**
 * Internal user-profile, blocked-list & ban lookup endpoints backed by PostgreSQL `auth_db`.
 * Called by payment-service, video-service, live-service, and admin-service.
 */
@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final JdbcClient jdbc;
    private final InternalSecurity security;

    public InternalUserController(JdbcClient jdbc, InternalSecurity security) {
        this.jdbc = jdbc;
        this.security = security;
    }

    public record BatchIdsReq(List<String> ids) {}

    @PostMapping("/batch")
    public Map<String, InternalEventClient.UserSummary> batch(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody BatchIdsReq req) {
        security.verify(secret);
        if (req == null || req.ids() == null || req.ids().isEmpty()) return Map.of();
        List<String> ids = req.ids().stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();

        Map<String, InternalEventClient.UserSummary> out = new LinkedHashMap<>();
        jdbc.sql("SELECT id, username, avatar, email FROM users WHERE id IN (:ids)")
                .param("ids", ids)
                .query(rs -> {
                    String id = rs.getString("id");
                    if (id != null) {
                        out.put(id, new InternalEventClient.UserSummary(
                                id,
                                nullToEmpty(rs.getString("username")),
                                nullToEmpty(rs.getString("avatar")),
                                nullToEmpty(rs.getString("email"))));
                    }
                });
        return out;
    }

    @GetMapping("/by-email")
    public InternalEventClient.UserSummary byEmail(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam String email) {
        security.verify(secret);
        if (email == null || email.isBlank()) return null;
        return jdbc.sql("SELECT id, username, avatar, email FROM users WHERE LOWER(email) = LOWER(?) LIMIT 1")
                .param(email)
                .query((rs, i) -> new InternalEventClient.UserSummary(
                        rs.getString("id"),
                        nullToEmpty(rs.getString("username")),
                        nullToEmpty(rs.getString("avatar")),
                        nullToEmpty(rs.getString("email"))))
                .optional()
                .orElse(null);
    }

    @GetMapping("/search")
    public List<String> search(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam String q) {
        security.verify(secret);
        if (q == null || q.isBlank()) return List.of();
        String like = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        return jdbc.sql("SELECT id FROM users WHERE LOWER(username) LIKE ? LIMIT 200")
                .param(like)
                .query(String.class)
                .list();
    }

    @GetMapping("/banned")
    public Map<String, Long> banned(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret) {
        security.verify(secret);
        Map<String, Long> out = new LinkedHashMap<>();
        jdbc.sql("SELECT id, banned_until FROM users WHERE banned_until IS NOT NULL AND banned_until > NOW()")
                .query(rs -> {
                    String id = rs.getString("id");
                    Timestamp ts = rs.getTimestamp("banned_until");
                    if (id != null && ts != null) out.put(id, ts.getTime());
                });
        return out;
    }

    @GetMapping("/{userId}/blocked-ids")
    public List<String> blockedIds(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String userId) {
        security.verify(secret);
        return jdbc.sql("SELECT blocked_id FROM blocked_users WHERE user_id = ?")
                .param(userId)
                .query(String.class)
                .list();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
