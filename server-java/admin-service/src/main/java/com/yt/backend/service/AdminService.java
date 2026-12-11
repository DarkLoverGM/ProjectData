package com.yt.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.auth.AuthUser;
import com.yt.backend.auth.BanList;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.common.VideoRules;
import com.yt.backend.dto.PageResponse;
import com.yt.backend.dto.Paging;
import com.yt.backend.dto.admin.*;
import com.yt.backend.dto.studio.VideoMessageDto;
import com.yt.backend.dto.user.BanInfo;
import com.yt.backend.internal.InternalEventClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Admin BFF & Orchestrator backed by dedicated PostgreSQL `admin_db` (`admin_audit` + JSONB).
 * All user, video, comment, and membership operations delegate cleanly to peer microservices
 * via secured Internal REST APIs under strict Database-per-Service isolation.
 */
@Service
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);
    private static final String TZ = "Asia/Ho_Chi_Minh";

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final InternalEventClient events;
    private final MembershipService memberships;
    private final BanList banList;

    public AdminService(JdbcClient jdbc, ObjectMapper mapper, InternalEventClient events,
                        MembershipService memberships, BanList banList) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.events = events;
        this.memberships = memberships;
        this.banList = banList;
    }

    public record RemovedComment(String id, String videoId) {}
    public record PurgedComments(long deleted, List<RemovedComment> removed) {}
    public record DeletedUser(String username, long videos, PurgedComments comments) {}

    // ==================== DASHBOARD ====================

    @SuppressWarnings("unchecked")
    public StatsResponse getStats() {
        Map<String, Long> authStats = events.authGet("/internal/admin/auth/stats", new TypeReference<>() {});
        Map<String, Object> vidStats = events.videoGet("/internal/admin/video/stats", new TypeReference<>() {});

        List<StatsResponse.RecentVideo> recent = mapper.convertValue(
                vidStats.getOrDefault("recentVideos", List.of()),
                new TypeReference<List<StatsResponse.RecentVideo>>() {});

        return new StatsResponse(
                new StatsResponse.Users(
                        asLong(authStats.get("total")),
                        asLong(authStats.get("admins")),
                        asLong(authStats.get("banned"))),
                new StatsResponse.Videos(
                        asLong(vidStats.get("totalVideos")),
                        asLong(vidStats.get("visibleVideos")),
                        asLong(vidStats.get("totalViews"))),
                new StatsResponse.Total(asLong(vidStats.get("totalComments"))),
                new StatsResponse.Reports(
                        asLong(vidStats.get("totalCommentReports")),
                        asLong(vidStats.get("pendingCommentReports")),
                        asLong(authStats.get("pendingUserReports")),
                        asLong(vidStats.get("appealsPending"))),
                new StatsResponse.Total(asLong(vidStats.get("totalTags"))),
                recent);
    }

    // ==================== USERS ====================

    public PageResponse<AdminUserRow> listUsers(String search, String state, Paging p) {
        StringBuilder q = new StringBuilder("/internal/admin/auth/users?page=").append(p.page())
                .append("&size=").append(p.size());
        if (search != null && !search.isEmpty()) q.append("&search=").append(InternalEventClient.q(search));
        if (state != null && !state.isEmpty()) q.append("&state=").append(InternalEventClient.q(state));

        Map<String, Object> res = events.authGet(q.toString(), new TypeReference<>() {});
        List<Map<String, Object>> rawItems = mapper.convertValue(
                res.getOrDefault("items", List.of()), new TypeReference<>() {});
        long total = asLong(res.get("total"));

        List<String> ids = rawItems.stream().map(m -> String.valueOf(m.get("id"))).toList();
        Map<String, Long> videoCounts = ids.isEmpty() ? Map.of()
                : events.videoPost("/internal/admin/video/counts/by-user", Map.of("ids", ids), new TypeReference<>() {});

        List<AdminUserRow> items = rawItems.stream().map(m -> {
            String id = asString(m.get("id"));
            BanInfo ban = m.get("ban") == null ? null : mapper.convertValue(m.get("ban"), BanInfo.class);
            return new AdminUserRow(
                    id,
                    asString(m.get("username")),
                    asString(m.get("email")),
                    asString(m.get("avatar")),
                    asString(m.get("role")),
                    ban,
                    videoCounts.getOrDefault(id, 0L),
                    asLong(m.get("followers")),
                    asLong(m.get("pendingReports")));
        }).toList();
        return PageResponse.of(items, total, p);
    }

    public void setUserRole(String userId, String role) {
        events.authPatch("/internal/admin/auth/users/" + InternalEventClient.q(userId) + "/role",
                Map.of("role", role), null);
    }

    public BanResponse banUser(String userId, BanRequest req) {
        BanResponse res = events.authPost("/internal/admin/auth/users/" + InternalEventClient.q(userId) + "/ban",
                req, new TypeReference<>() {});
        if (res != null && res.until() != null) {
            banList.set(userId, res.until());
        }
        return res;
    }

    public void unbanUser(String userId) {
        events.authDelete("/internal/admin/auth/users/" + InternalEventClient.q(userId) + "/ban", null);
        banList.clear(userId);
    }

    public UserDetailResponse getUserDetail(String id) {
        Map<String, Object> u = events.authGet("/internal/admin/auth/users/" + InternalEventClient.q(id),
                new TypeReference<>() {});
        Map<String, Object> v = events.videoGet("/internal/admin/video/users/" + InternalEventClient.q(id) + "/summary",
                new TypeReference<>() {});

        List<String> loginMethods = mapper.convertValue(u.getOrDefault("loginMethods", List.of()), new TypeReference<>() {});
        BanInfo ban = u.get("ban") == null ? null : mapper.convertValue(u.get("ban"), BanInfo.class);
        Date createdAt = u.get("createdAt") == null ? null : mapper.convertValue(u.get("createdAt"), Date.class);
        List<UserDetailResponse.RecentComment> recentComments = mapper.convertValue(
                v.getOrDefault("recentComments", List.of()), new TypeReference<>() {});
        List<AuditDto> history = findAuditByTargetId(id, 10);

        return new UserDetailResponse(
                asString(u.get("id")),
                asString(u.get("username")),
                asString(u.get("email")),
                asString(u.get("avatar")),
                asString(u.get("role")),
                createdAt,
                loginMethods,
                ban,
                new UserDetailResponse.Counts(
                        asLong(v.get("videos")),
                        asLong(v.get("visibleVideos")),
                        asLong(v.get("views")),
                        asLong(v.get("comments")),
                        asLong(u.get("followers")),
                        asLong(u.get("following")),
                        asLong(u.get("pendingReports")),
                        asLong(u.get("totalReports")),
                        asLong(v.get("commentReports"))),
                recentComments,
                history);
    }

    public PurgedComments purgeUserComments(String userId) {
        return events.videoDelete("/internal/admin/video/users/" + InternalEventClient.q(userId) + "/comments",
                new TypeReference<>() {});
    }

    public ModifiedResponse setUserVideosStatus(String userId, int status) {
        return events.videoPatch("/internal/admin/video/users/" + InternalEventClient.q(userId) + "/videos/status",
                Map.of("status", status), new TypeReference<>() {});
    }

    public DeletedUser deleteUser(String userId) {
        // 1. Validate & delete user + auth relations on auth-user-service (rejects admin deletion cleanly first)
        Map<String, Object> authRes = events.authDelete("/internal/admin/auth/users/" + InternalEventClient.q(userId),
                new TypeReference<>() {});
        String username = asString(authRes.get("username"));

        // 2. Cascade delete user's videos, comments, libraries, reactions on video-service
        Map<String, Object> vidRes = events.videoDelete("/internal/admin/video/users/" + InternalEventClient.q(userId) + "/content",
                new TypeReference<>() {});
        long videoCount = asLong(vidRes.get("videos"));
        PurgedComments removed = vidRes.get("comments") == null
                ? new PurgedComments(0, List.of())
                : mapper.convertValue(vidRes.get("comments"), PurgedComments.class);

        // 3. Remove memberships on payment-service + local BanList
        memberships.removeUser(userId);
        banList.clear(userId);
        return new DeletedUser(username, videoCount, removed);
    }

    // ==================== VIDEOS ====================

    public PageResponse<AdminVideoRow> listVideos(String search, String status, String moderation, Paging p) {
        StringBuilder q = new StringBuilder("/internal/admin/video/videos?page=").append(p.page())
                .append("&size=").append(p.size());
        if (search != null && !search.isEmpty()) q.append("&search=").append(InternalEventClient.q(search));
        if (status != null && !status.isEmpty()) q.append("&status=").append(InternalEventClient.q(status));
        if (moderation != null && !moderation.isEmpty()) q.append("&moderation=").append(InternalEventClient.q(moderation));
        return events.videoGet(q.toString(), new TypeReference<>() {});
    }

    public List<VideoRules.Rule> getVideoRules() {
        return VideoRules.VIDEO_RULES;
    }

    public VideoReviewResponse getVideoForReview(String videoId, String reviewUrl) {
        Map<String, Object> v = events.videoGet("/internal/admin/video/videos/" + InternalEventClient.q(videoId),
                new TypeReference<>() {});
        String userId = asString(v.get("userId"));
        VideoReviewResponse.Uploader uploaderDto = null;
        if (userId != null && !userId.isBlank()) {
            try {
                Map<String, Object> u = events.authGet("/internal/admin/auth/users/" + InternalEventClient.q(userId),
                        new TypeReference<>() {});
                BanInfo ban = u.get("ban") == null ? null : mapper.convertValue(u.get("ban"), BanInfo.class);
                uploaderDto = new VideoReviewResponse.Uploader(
                        asString(u.get("id")),
                        asString(u.get("username")),
                        asString(u.get("avatar")),
                        ban,
                        asLong(v.get("uploaderVideoCount")),
                        asLong(v.get("uploaderBlockedCount")));
            } catch (Exception ignored) {}
        }

        List<AuditDto> history = findAuditByTargetTypeAndId("video", videoId, 10);
        Map<String, Object> speciallist = v.get("speciallist") == null ? null
                : mapper.convertValue(v.get("speciallist"), new TypeReference<>() {});
        Date uploadAt = v.get("uploadAt") == null ? null : mapper.convertValue(v.get("uploadAt"), Date.class);
        Date mediaUpdatedAt = v.get("mediaUpdatedAt") == null ? null : mapper.convertValue(v.get("mediaUpdatedAt"), Date.class);
        ModerationDto moderation = v.get("moderation") == null ? null : mapper.convertValue(v.get("moderation"), ModerationDto.class);
        AppealDto appeal = v.get("appeal") == null ? null : mapper.convertValue(v.get("appeal"), AppealDto.class);
        List<VideoMessageDto> msgs = mapper.convertValue(v.getOrDefault("messages", List.of()), new TypeReference<>() {});
        List<String> tagNames = mapper.convertValue(v.getOrDefault("tags", List.of()), new TypeReference<>() {});
        VideoReviewResponse.Stats stats = mapper.convertValue(v.get("stats"), VideoReviewResponse.Stats.class);

        return new VideoReviewResponse(
                asString(v.get("id")),
                asString(v.get("title")),
                asString(v.get("slug")),
                asString(v.get("description")),
                asString(v.get("src")),
                asString(v.get("thumbnail")),
                asString(v.get("videoGroup")),
                speciallist,
                v.get("status") == null ? null : ((Number) v.get("status")).intValue(),
                uploadAt,
                moderation,
                appeal,
                mediaUpdatedAt,
                msgs,
                tagNames,
                stats,
                uploaderDto,
                history,
                reviewUrl);
    }

    public ModerateResponse moderateVideo(String videoId, ModerateRequest req, AuthUser admin) {
        Map<String, Object> cmd = new LinkedHashMap<>();
        cmd.put("decision", req.decision());
        cmd.put("rules", req.rules());
        cmd.put("note", req.note());
        cmd.put("atTime", req.atTime());
        cmd.put("adminId", admin.id());
        cmd.put("adminUsername", admin.username());
        return events.videoPost("/internal/admin/video/videos/" + InternalEventClient.q(videoId) + "/moderate",
                cmd, new TypeReference<>() {});
    }

    public ReplyResponse replyVideoMessage(String videoId, String content, AuthUser admin) {
        Map<String, Object> cmd = Map.of(
                "content", content == null ? "" : content,
                "adminId", admin.id(),
                "adminUsername", admin.username());
        return events.videoPost("/internal/admin/video/videos/" + InternalEventClient.q(videoId) + "/messages",
                cmd, new TypeReference<>() {});
    }

    public ModifiedResponse setVideosStatus(List<String> ids, int status) {
        return events.videoPatch("/internal/admin/video/videos/status",
                Map.of("ids", ids, "status", status), new TypeReference<>() {});
    }

    public void setVideoStatus(String videoId, int status) {
        events.videoPatch("/internal/admin/video/videos/" + InternalEventClient.q(videoId) + "/status",
                Map.of("status", status), null);
    }

    // ==================== COMMENT REPORTS & COMMENTS ====================

    public PageResponse<CommentReportRow> listCommentReports(String status, Paging p) {
        StringBuilder q = new StringBuilder("/internal/admin/video/reports/comments?page=").append(p.page())
                .append("&size=").append(p.size());
        if (status != null && !status.isEmpty()) q.append("&status=").append(InternalEventClient.q(status));
        return events.videoGet(q.toString(), new TypeReference<>() {});
    }

    public void setCommentReportStatus(String reportId, int status) {
        events.videoPatch("/internal/admin/video/reports/comments/" + InternalEventClient.q(reportId) + "/status",
                Map.of("status", status), null);
    }

    public String deleteComment(String commentId) {
        Map<String, Object> res = events.videoDelete("/internal/admin/video/comments/" + InternalEventClient.q(commentId),
                new TypeReference<>() {});
        return res == null ? null : asString(res.get("videoId"));
    }

    // ==================== USER REPORTS ====================

    public PageResponse<UserReportRow> listUserReports(String status, Paging p) {
        StringBuilder q = new StringBuilder("/internal/admin/auth/reports/users?page=").append(p.page())
                .append("&size=").append(p.size());
        if (status != null && !status.isEmpty()) q.append("&status=").append(InternalEventClient.q(status));
        return events.authGet(q.toString(), new TypeReference<>() {});
    }

    public void setUserReportStatus(String reportId, String status) {
        events.authPatch("/internal/admin/auth/reports/users/" + InternalEventClient.q(reportId) + "/status",
                Map.of("status", status), null);
    }

    // ==================== ANALYTICS ====================

    public AnalyticsResponse getAnalytics(String daysParam) {
        int days = daysParam != null && Set.of("7", "30", "90").contains(daysParam) ? Integer.parseInt(daysParam) : 30;
        List<String> labels = lastDays(days);

        Map<String, List<Long>> authDaily = events.authGet("/internal/admin/auth/analytics/daily?days=" + days,
                new TypeReference<>() {});
        Map<String, Object> vid = events.videoGet("/internal/admin/video/analytics?days=" + days,
                new TypeReference<>() {});

        List<Long> userSeries = authDaily.getOrDefault("users", zeros(days));
        List<Long> userReportSeries = authDaily.getOrDefault("userReports", zeros(days));
        List<Long> videoSeries = mapper.convertValue(vid.getOrDefault("videoSeries", zeros(days)), new TypeReference<>() {});
        List<Long> commentSeries = mapper.convertValue(vid.getOrDefault("commentSeries", zeros(days)), new TypeReference<>() {});
        List<Long> commentReportSeries = mapper.convertValue(vid.getOrDefault("commentReportSeries", zeros(days)), new TypeReference<>() {});

        List<Long> reports = new ArrayList<>(labels.size());
        for (int i = 0; i < labels.size(); i++) {
            long u = i < userReportSeries.size() ? userReportSeries.get(i) : 0L;
            long c = i < commentReportSeries.size() ? commentReportSeries.get(i) : 0L;
            reports.add(u + c);
        }

        List<AnalyticsResponse.TopVideo> topVideos = mapper.convertValue(
                vid.getOrDefault("topVideos", List.of()), new TypeReference<>() {});
        List<Map<String, Object>> rawCreators = mapper.convertValue(
                vid.getOrDefault("topCreators", List.of()), new TypeReference<>() {});
        List<String> creatorIds = rawCreators.stream().map(c -> asString(c.get("userId")))
                .filter(s -> s != null && !s.isBlank()).toList();
        Map<String, Long> followers = creatorIds.isEmpty() ? Map.of()
                : events.authPost("/internal/admin/auth/counts/followers", Map.of("ids", creatorIds), new TypeReference<>() {});

        List<AnalyticsResponse.TopCreator> topCreators = rawCreators.stream().map(c -> {
            String cid = asString(c.get("userId"));
            return new AnalyticsResponse.TopCreator(
                    cid, asString(c.get("username")), asLong(c.get("views")), asLong(c.get("videos")),
                    cid == null ? 0L : followers.getOrDefault(cid, 0L));
        }).toList();

        List<AnalyticsResponse.TopTag> topTags = mapper.convertValue(
                vid.getOrDefault("topTags", List.of()), new TypeReference<>() {});

        return new AnalyticsResponse(
                days,
                labels,
                new AnalyticsResponse.Series(userSeries, videoSeries, commentSeries, reports),
                new AnalyticsResponse.Reactions(asLong(vid.get("likes")), asLong(vid.get("dislikes"))),
                topVideos,
                topCreators,
                topTags);
    }

    // ==================== BROADCAST ====================

    public SentResponse broadcast(BroadcastRequest req) {
        return events.authPost("/internal/admin/auth/broadcast", req, new TypeReference<>() {});
    }

    // ==================== AUDIT LOG (PostgreSQL admin_db + JSONB) ====================

    public void audit(AuthUser admin, String action, String targetType, String targetId, String targetLabel,
                      Map<String, Object> detail, String ip) {
        try {
            if ("user".equals(targetType) && targetId != null && targetLabel == null) {
                InternalEventClient.UserSummary u = events.fetchUserById(targetId);
                if (u != null && !u.username().isBlank()) targetLabel = u.username();
            }
            String detailJson = detail == null ? null : mapper.writeValueAsString(detail);
            jdbc.sql("""
                    INSERT INTO admin_audit (id, admin_id, admin_name, action, target_type, target_id, target_label, detail, ip, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, NOW())
                    """)
                    .params(
                            MongoUtils.uuid(),
                            admin == null ? null : admin.id(),
                            admin == null ? null : admin.username(),
                            action,
                            targetType,
                            targetId,
                            targetLabel,
                            detailJson,
                            ip)
                    .update();
        } catch (Exception err) {
            log.error("Admin audit error: {}", err.getMessage());
        }
    }

    public AuditPageResponse listAudit(String action, String admin, String target, Paging p) {
        List<String> where = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (action != null && !action.isEmpty()) {
            where.add("action = ?");
            params.add(action);
        }
        if (admin != null && !admin.isEmpty()) {
            where.add("LOWER(admin_name) LIKE ?");
            params.add("%" + admin.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (target != null && !target.isEmpty()) {
            where.add("(target_id = ? OR LOWER(target_label) LIKE ?)");
            params.add(target);
            params.add("%" + target.trim().toLowerCase(Locale.ROOT) + "%");
        }
        String clause = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

        Long total = jdbc.sql("SELECT COUNT(*) FROM admin_audit" + clause).params(params).query(Long.class).single();

        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(p.size());
        pageParams.add((p.page() - 1) * p.size());

        List<AuditDto> items = jdbc.sql("""
                SELECT id, admin_id, admin_name, action, target_type, target_id, target_label, detail::text AS detail_json, ip, created_at
                FROM admin_audit
                """ + clause + " ORDER BY created_at DESC LIMIT ? OFFSET ?")
                .params(pageParams)
                .query(this::mapAudit)
                .list();

        List<String> actions = jdbc.sql("SELECT DISTINCT action FROM admin_audit WHERE action IS NOT NULL ORDER BY action ASC")
                .query(String.class)
                .list();

        return new AuditPageResponse(items, total == null ? 0L : total, p.page(), p.size(), actions);
    }

    private List<AuditDto> findAuditByTargetId(String targetId, int limit) {
        return jdbc.sql("""
                SELECT id, admin_id, admin_name, action, target_type, target_id, target_label, detail::text AS detail_json, ip, created_at
                FROM admin_audit WHERE target_id = ? ORDER BY created_at DESC LIMIT ?
                """)
                .params(targetId, limit)
                .query(this::mapAudit)
                .list();
    }

    private List<AuditDto> findAuditByTargetTypeAndId(String targetType, String targetId, int limit) {
        return jdbc.sql("""
                SELECT id, admin_id, admin_name, action, target_type, target_id, target_label, detail::text AS detail_json, ip, created_at
                FROM admin_audit WHERE target_type = ? AND target_id = ? ORDER BY created_at DESC LIMIT ?
                """)
                .params(targetType, targetId, limit)
                .query(this::mapAudit)
                .list();
    }

    private AuditDto mapAudit(ResultSet rs, int rowNum) throws SQLException {
        Map<String, Object> detail = null;
        String json = rs.getString("detail_json");
        if (json != null && !json.isBlank()) {
            try {
                detail = mapper.readValue(json, new TypeReference<>() {});
            } catch (Exception ignored) {}
        }
        Timestamp ts = rs.getTimestamp("created_at");
        return new AuditDto(
                rs.getString("id"),
                rs.getString("admin_id"),
                rs.getString("admin_name"),
                rs.getString("action"),
                rs.getString("target_type"),
                rs.getString("target_id"),
                rs.getString("target_label"),
                detail,
                rs.getString("ip"),
                ts == null ? null : new Date(ts.getTime()));
    }

    // ==================== HELPERS ====================

    private static long asLong(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static String asString(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static List<Long> zeros(int n) {
        return Collections.nCopies(n, 0L);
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
