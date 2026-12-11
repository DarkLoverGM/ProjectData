package com.yt.backend.controller;

import com.yt.backend.auth.BanList;
import com.yt.backend.auth.UserBans;
import com.yt.backend.common.ApiException;
import com.yt.backend.common.FileStorage;
import com.yt.backend.dto.PageResponse;
import com.yt.backend.dto.Paging;
import com.yt.backend.dto.admin.*;
import com.yt.backend.dto.user.BanInfo;
import com.yt.backend.entity.User;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.internal.InternalSecurity;
import com.yt.backend.service.NotificationService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Internal Admin API on auth-user-service backed by PostgreSQL `auth_db`.
 * Keeps `admin-service` 100% decoupled from `auth_db` under strict Database-per-Service isolation.
 */
@RestController
@RequestMapping("/internal/admin/auth")
public class InternalAuthAdminController {

    private static final String TZ = "Asia/Ho_Chi_Minh";

    private final JdbcClient jdbc;
    private final BanList banList;
    private final InternalEventClient events;
    private final NotificationService notifications;
    private final FileStorage storage;
    private final InternalSecurity security;

    public InternalAuthAdminController(JdbcClient jdbc, BanList banList, InternalEventClient events,
                                       NotificationService notifications, FileStorage storage,
                                       InternalSecurity security) {
        this.jdbc = jdbc;
        this.banList = banList;
        this.events = events;
        this.notifications = notifications;
        this.storage = storage;
        this.security = security;
    }

    public record RoleBody(String role) {}
    public record StatusBody(String status) {}
    public record IdsBody(List<String> ids) {}

    private static User mapUser(ResultSet rs, int rowNum) throws SQLException {
        User u = new User();
        u.setId(rs.getString("id"));
        u.setUsername(rs.getString("username"));
        u.setEmail(rs.getString("email"));
        u.setPassword(rs.getString("password"));
        u.setRole(rs.getString("role"));
        u.setAvatar(rs.getString("avatar"));
        u.setBanner(rs.getString("banner"));
        u.setGoogleId(rs.getString("google_id"));
        Timestamp c = rs.getTimestamp("created_at");
        u.setCreatedAt(c == null ? null : new Date(c.getTime()));
        Timestamp b = rs.getTimestamp("banned_until");
        u.setBannedUntil(b == null ? null : new Date(b.getTime()));
        u.setBanReason(rs.getString("ban_reason"));
        return u;
    }

    private User requireUser(String id, boolean notFound) {
        return jdbc.sql("SELECT * FROM users WHERE id = ? LIMIT 1")
                .param(id)
                .query(InternalAuthAdminController::mapUser)
                .optional()
                .orElseThrow(() -> notFound ? ApiException.notFound("Không tìm thấy user") : ApiException.badRequest("Không tìm thấy user"));
    }

    @GetMapping("/stats")
    public Map<String, Long> stats(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret) {
        security.verify(secret);
        Map<String, Long> userStats = jdbc.sql("""
                SELECT
                    COUNT(*) AS total,
                    COUNT(*) FILTER (WHERE role = 'admin') AS admins,
                    COUNT(*) FILTER (WHERE banned_until IS NOT NULL AND banned_until > NOW()) AS banned
                FROM users
                """).query((rs, i) -> Map.of(
                "total", rs.getLong("total"),
                "admins", rs.getLong("admins"),
                "banned", rs.getLong("banned")
        )).single();
        Long pendingUserReports = jdbc.sql("SELECT COUNT(*) FROM user_reports WHERE status = 'pending'")
                .query(Long.class).single();
        Map<String, Long> out = new LinkedHashMap<>(userStats);
        out.put("pendingUserReports", pendingUserReports == null ? 0L : pendingUserReports);
        return out;
    }

    @GetMapping("/users")
    public Map<String, Object> listUsers(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String state,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        security.verify(secret);
        List<String> where = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            where.add("(LOWER(username) LIKE ? OR LOWER(email) LIKE ? OR id = ?)");
            params.add(like);
            params.add(like);
            params.add(search.trim());
        }
        if ("banned".equals(state)) where.add("banned_until IS NOT NULL AND banned_until > NOW()");
        if ("admin".equals(state)) where.add("role = 'admin'");
        String clause = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

        Long total = jdbc.sql("SELECT COUNT(*) FROM users" + clause).params(params).query(Long.class).single();
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add(Math.max(0, (page - 1) * size));

        List<User> rows = jdbc.sql("SELECT * FROM users" + clause + " ORDER BY LOWER(username) ASC, id ASC LIMIT ? OFFSET ?")
                .params(pageParams).query(InternalAuthAdminController::mapUser).list();

        List<String> ids = rows.stream().map(User::getId).toList();
        Map<String, Long> followers = countMap("followers", "following_id", ids, null);
        Map<String, Long> pendingReports = countMap("user_reports", "reported_user", ids, "status = 'pending'");

        List<Map<String, Object>> items = rows.stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("email", u.getEmail());
            m.put("avatar", u.getAvatar());
            m.put("role", u.getRole());
            m.put("ban", BanInfo.from(UserBans.activeBan(u)));
            m.put("followers", followers.getOrDefault(u.getId(), 0L));
            m.put("pendingReports", pendingReports.getOrDefault(u.getId(), 0L));
            return m;
        }).toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("items", items);
        res.put("total", total == null ? 0L : total);
        return res;
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> userDetail(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id) {
        security.verify(secret);
        User user = requireUser(id, true);
        List<String> loginMethods = new ArrayList<>();
        if (user.hasPassword()) loginMethods.add("password");
        if (user.getGoogleId() != null && !user.getGoogleId().isEmpty()) loginMethods.add("google");

        Long followers = jdbc.sql("SELECT COUNT(*) FROM followers WHERE following_id = ?").param(id).query(Long.class).single();
        Long following = jdbc.sql("SELECT COUNT(*) FROM followers WHERE follower_id = ?").param(id).query(Long.class).single();
        Long pendingReports = jdbc.sql("SELECT COUNT(*) FROM user_reports WHERE reported_user = ? AND status = 'pending'")
                .param(id).query(Long.class).single();
        Long totalReports = jdbc.sql("SELECT COUNT(*) FROM user_reports WHERE reported_user = ?")
                .param(id).query(Long.class).single();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", user.getId());
        out.put("username", user.getUsername());
        out.put("email", user.getEmail());
        out.put("avatar", user.getAvatar());
        out.put("role", user.getRole());
        out.put("createdAt", user.getCreatedAt());
        out.put("loginMethods", loginMethods);
        out.put("ban", BanInfo.from(UserBans.activeBan(user)));
        out.put("followers", followers == null ? 0L : followers);
        out.put("following", following == null ? 0L : following);
        out.put("pendingReports", pendingReports == null ? 0L : pendingReports);
        out.put("totalReports", totalReports == null ? 0L : totalReports);
        return out;
    }

    @PatchMapping("/users/{id}/role")
    public Map<String, Object> setRole(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody RoleBody body) {
        security.verify(secret);
        int updated = jdbc.sql("UPDATE users SET role = ? WHERE id = ?").params(body.role(), id).update();
        if (updated == 0) throw ApiException.badRequest("Không tìm thấy user");
        return Map.of("ok", true);
    }

    @PostMapping("/users/{id}/ban")
    @Transactional
    public BanResponse banUser(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody BanRequest req) {
        security.verify(secret);
        User user = requireUser(id, false);
        if (user.isAdmin()) throw ApiException.badRequest("Không thể khoá admin, hãy bỏ quyền admin trước");

        double days = req.days();
        Date until = days == 0 ? BanList.PERMANENT : new Date(System.currentTimeMillis() + (long) (days * 86_400_000L));
        String reason = req.reason() == null ? "" : req.reason().trim();
        jdbc.sql("UPDATE users SET banned_until = ?, ban_reason = ? WHERE id = ?")
                .params(new Timestamp(until.getTime()), reason, id).update();
        banList.set(id, until);
        events.syncBanAcrossServices(id, until.getTime());
        long resolved = jdbc.sql("UPDATE user_reports SET status = 'resolved', resolved_at = NOW() WHERE reported_user = ? AND status = 'pending'")
                .param(id).update();
        return new BanResponse(true, user.getUsername(), until, days == 0, resolved);
    }

    @DeleteMapping("/users/{id}/ban")
    public Map<String, Object> unbanUser(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id) {
        security.verify(secret);
        int updated = jdbc.sql("UPDATE users SET banned_until = NULL, ban_reason = NULL WHERE id = ?").param(id).update();
        if (updated == 0) throw ApiException.badRequest("Không tìm thấy user");
        banList.clear(id);
        events.syncBanAcrossServices(id, null);
        return Map.of("ok", true);
    }

    @DeleteMapping("/users/{id}")
    @Transactional
    public Map<String, Object> deleteUser(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id) {
        security.verify(secret);
        User user = requireUser(id, false);
        if (user.isAdmin()) throw ApiException.badRequest("Không thể xoá admin, hãy bỏ quyền admin trước");

        jdbc.sql("DELETE FROM followers WHERE follower_id = ? OR following_id = ?").params(id, id).update();
        jdbc.sql("DELETE FROM blocked_users WHERE user_id = ? OR blocked_id = ?").params(id, id).update();
        jdbc.sql("DELETE FROM notifications WHERE user_id = ?").param(id).update();
        jdbc.sql("DELETE FROM user_reports WHERE reporter = ? OR reported_user = ?").params(id, id).update();
        jdbc.sql("DELETE FROM password_resets WHERE user_id = ?").param(id).update();
        jdbc.sql("DELETE FROM push_tokens WHERE user_id = ?").param(id).update();
        if (user.getEmail() != null) {
            jdbc.sql("DELETE FROM email_verifications WHERE email = ?").param(user.getEmail()).update();
        }
        jdbc.sql("DELETE FROM users WHERE id = ?").param(id).update();

        banList.clear(id);
        events.syncBanAcrossServices(id, null);
        storage.removeStored(user.getAvatar());
        storage.removeStored(user.getBanner());
        return Map.of("username", user.getUsername() == null ? "" : user.getUsername());
    }

    @GetMapping("/reports/users")
    public PageResponse<UserReportRow> listUserReports(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        security.verify(secret);
        String s = status == null ? "pending" : status;
        List<String> where = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        where.add("comment_id IS NULL");
        if (Set.of("pending", "resolved", "dismissed").contains(s)) {
            where.add("status = ?");
            params.add(s);
        }
        String clause = " WHERE " + String.join(" AND ", where);
        Long total = jdbc.sql("SELECT COUNT(*) FROM user_reports" + clause).params(params).query(Long.class).single();

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(size);
        pageParams.add(Math.max(0, (page - 1) * size));

        record RawReport(String id, String reportedUser, String reporter, String reason, String detail,
                         String status, Date createdAt, Date resolvedAt) {}
        List<RawReport> rows = jdbc.sql("""
                SELECT id, reported_user, reporter, reason, detail, status, created_at, resolved_at
                FROM user_reports
                """ + clause + " ORDER BY created_at DESC LIMIT ? OFFSET ?")
                .params(pageParams)
                .query((rs, i) -> {
                    Timestamp c = rs.getTimestamp("created_at");
                    Timestamp r = rs.getTimestamp("resolved_at");
                    return new RawReport(
                            rs.getString("id"), rs.getString("reported_user"), rs.getString("reporter"),
                            rs.getString("reason"), rs.getString("detail"), rs.getString("status"),
                            c == null ? null : new Date(c.getTime()), r == null ? null : new Date(r.getTime()));
                })
                .list();

        Set<String> userIds = new LinkedHashSet<>();
        List<String> reportedIds = new ArrayList<>();
        for (RawReport r : rows) {
            if (r.reportedUser() != null) {
                userIds.add(r.reportedUser());
                reportedIds.add(r.reportedUser());
            }
            if (r.reporter() != null) userIds.add(r.reporter());
        }
        Map<String, User> userMap = new LinkedHashMap<>();
        if (!userIds.isEmpty()) {
            jdbc.sql("SELECT * FROM users WHERE id IN (:ids)")
                    .param("ids", List.copyOf(userIds))
                    .query(InternalAuthAdminController::mapUser)
                    .list()
                    .forEach(u -> userMap.put(u.getId(), u));
        }
        Map<String, Long> pendingAgainst = countMap("user_reports", "reported_user", reportedIds, "status = 'pending'");

        List<UserReportRow> items = rows.stream().map(r -> {
            User target = r.reportedUser() == null ? null : userMap.get(r.reportedUser());
            User rep = r.reporter() == null ? null : userMap.get(r.reporter());
            return new UserReportRow(
                    r.id(), r.reportedUser(), r.reporter(), r.reason(), r.detail(),
                    r.status(), r.createdAt(), r.resolvedAt(),
                    rep == null ? null : rep.getUsername(),
                    target == null ? null : target.getUsername(),
                    target == null ? null : target.getAvatar(),
                    target == null ? null : target.getRole(),
                    BanInfo.from(UserBans.activeBan(target)),
                    r.reportedUser() == null ? 0L : pendingAgainst.getOrDefault(r.reportedUser(), 0L));
        }).toList();

        return PageResponse.of(items, total == null ? 0L : total, Paging.of(String.valueOf(page), String.valueOf(size)));
    }

    @PatchMapping("/reports/users/{id}/status")
    public Map<String, Object> setUserReportStatus(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody StatusBody body) {
        security.verify(secret);
        String st = body.status();
        int updated = "pending".equals(st)
                ? jdbc.sql("UPDATE user_reports SET status = ?, resolved_at = NULL WHERE id = ?").params(st, id).update()
                : jdbc.sql("UPDATE user_reports SET status = ?, resolved_at = NOW() WHERE id = ?").params(st, id).update();
        if (updated == 0) throw ApiException.badRequest("Không tìm thấy báo cáo");
        return Map.of("ok", true);
    }

    @PostMapping("/broadcast")
    public SentResponse broadcast(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody BroadcastRequest req) {
        security.verify(secret);
        List<String> ids = switch (req.audience()) {
            case "all" -> jdbc.sql("SELECT id FROM users").query(String.class).list();
            case "admins" -> jdbc.sql("SELECT id FROM users WHERE role = 'admin'").query(String.class).list();
            default -> {
                if (req.userId() == null || req.userId().isEmpty()) {
                    throw ApiException.badRequest("Đối tượng nhận không hợp lệ");
                }
                yield jdbc.sql("SELECT id FROM users WHERE id = ?").param(req.userId()).query(String.class).list();
            }
        };
        if (ids.isEmpty()) throw ApiException.badRequest("Không có người nhận nào");
        notifications.sendMany(ids, req.title().trim(), req.content().trim(), null);
        return new SentResponse(true, ids.size());
    }

    @PostMapping("/counts/followers")
    public Map<String, Long> followerCounts(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody IdsBody body) {
        security.verify(secret);
        if (body == null || body.ids() == null || body.ids().isEmpty()) return Map.of();
        return countMap("followers", "following_id", body.ids(), null);
    }

    @GetMapping("/analytics/daily")
    public Map<String, List<Long>> dailyAnalytics(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam(defaultValue = "30") int days) {
        security.verify(secret);
        int safeDays = Set.of(7, 30, 90).contains(days) ? days : 30;
        List<String> labels = lastDays(safeDays);
        Timestamp since = Timestamp.from(LocalDate.parse(labels.get(0)).atStartOfDay(ZoneId.of("+07:00")).toInstant());

        List<Long> userSeries = perDay("users", "created_at", labels, since);
        List<Long> reportSeries = perDay("user_reports", "created_at", labels, since);
        return Map.of("users", userSeries, "userReports", reportSeries);
    }

    private List<Long> perDay(String table, String column, List<String> labels, Timestamp since) {
        Map<String, Long> map = new LinkedHashMap<>();
        jdbc.sql("SELECT TO_CHAR(" + column + " AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS day, COUNT(*) AS n "
                        + "FROM " + table + " WHERE " + column + " >= ? GROUP BY day")
                .param(since)
                .query(rs -> { map.put(rs.getString("day"), rs.getLong("n")); });
        return labels.stream().map(d -> map.getOrDefault(d, 0L)).toList();
    }

    private Map<String, Long> countMap(String table, String column, Collection<String> ids, String extraWhere) {
        List<String> clean = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) return Map.of();
        String sql = "SELECT " + column + " AS k, COUNT(*) AS n FROM " + table + " WHERE " + column + " IN (:ids)"
                + (extraWhere == null ? "" : " AND " + extraWhere) + " GROUP BY " + column;
        Map<String, Long> out = new LinkedHashMap<>();
        jdbc.sql(sql).param("ids", clean).query(rs -> { out.put(rs.getString("k"), rs.getLong("n")); });
        return out;
    }

    private static List<String> lastDays(int n) {
        ZoneId zone = ZoneId.of(TZ);
        long now = System.currentTimeMillis();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(LocalDate.ofInstant(Instant.ofEpochMilli(now - (long) (n - 1 - i) * 86_400_000L), zone).toString());
        }
        return out;
    }
}
