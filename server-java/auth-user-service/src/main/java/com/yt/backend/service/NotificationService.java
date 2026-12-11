package com.yt.backend.service;

import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.notification.NotificationDto;
import com.yt.backend.entity.Notification;
import com.yt.backend.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/** Thong bao trong app (luu PostgreSQL `auth_db`) + gui kem push (PushService) */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int BATCH = 500;

    private final JdbcClient jdbc;
    private final JdbcTemplate jdbcTemplate;
    private final PushService push;

    public NotificationService(JdbcClient jdbc, JdbcTemplate jdbcTemplate, PushService push) {
        this.jdbc = jdbc;
        this.jdbcTemplate = jdbcTemplate;
        this.push = push;
    }

    public void send(String userId, String title, String content, String link) {
        if (userId == null || userId.isEmpty()) return;
        try {
            jdbc.sql("""
                    INSERT INTO notifications (id, user_id, title, content, link, is_read, created_at)
                    VALUES (?, ?, ?, ?, ?, 0, NOW())
                    """)
                    .params(MongoUtils.uuid(), userId, title == null ? "" : title,
                            content == null ? "" : content, link)
                    .update();
            push.sendPush(List.of(userId), title, content, link);
        } catch (RuntimeException e) {
            log.error("Error sending notification", e);
        }
    }

    public void send(String userId, String title, String content) {
        send(userId, title, content, null);
    }

    public int sendMany(Collection<String> userIds, String title, String content) {
        return sendMany(userIds, title, content, null);
    }

    public int sendMany(Collection<String> userIds, String title, String content, String link) {
        List<String> ids = List.copyOf(userIds);
        String safeTitle = title == null ? "" : title;
        String safeContent = content == null ? "" : content;
        Timestamp now = new Timestamp(System.currentTimeMillis());
        for (int i = 0; i < ids.size(); i += BATCH) {
            List<String> chunk = ids.subList(i, Math.min(i + BATCH, ids.size()));
            jdbcTemplate.batchUpdate(
                    "INSERT INTO notifications (id, user_id, title, content, link, is_read, created_at) VALUES (?, ?, ?, ?, ?, 0, ?)",
                    chunk,
                    chunk.size(),
                    (ps, uid) -> {
                        ps.setString(1, MongoUtils.uuid());
                        ps.setString(2, uid);
                        ps.setString(3, safeTitle);
                        ps.setString(4, safeContent);
                        ps.setString(5, link);
                        ps.setTimestamp(6, now);
                    });
            push.sendPush(chunk, title, content, link);
        }
        return ids.size();
    }

    public int sendNotificationVideo(String title, String uploaderId) {
        try {
            String username = jdbc.sql("SELECT username FROM users WHERE id = ? LIMIT 1")
                    .param(uploaderId).query(String.class).optional().orElse(null);
            if (username == null) return 0;
            List<String> followers = jdbc.sql("SELECT DISTINCT follower_id FROM followers WHERE following_id = ? AND follower_id <> ?")
                    .params(uploaderId, uploaderId).query(String.class).list();
            if (followers.isEmpty()) return 0;
            return sendMany(followers, "Video mới", username + " vừa đăng video \"" + title + "\"");
        } catch (RuntimeException e) {
            log.error("Error sending video notification", e);
            return 0;
        }
    }

    public int sendNotificationLive(String streamId, String title, String hostId, String hostName) {
        try {
            List<String> followers = jdbc.sql("SELECT DISTINCT follower_id FROM followers WHERE following_id = ? AND follower_id <> ?")
                    .params(hostId, hostId).query(String.class).list();
            if (followers.isEmpty()) return 0;
            String name = hostName != null && !hostName.isBlank() ? hostName : "Kênh bạn theo dõi";
            return sendMany(followers, "🔴 Đang phát trực tiếp", name + " đang LIVE: \"" + title + "\"", "/live/" + streamId);
        } catch (RuntimeException e) {
            log.error("Error sending live notification", e);
            return 0;
        }
    }

    public List<NotificationDto> getNotifications(String userId) {
        User owner = jdbc.sql("SELECT * FROM users WHERE id = ? LIMIT 1")
                .param(userId).query(AuthService::mapUser).optional().orElse(null);
        List<Notification> list = jdbc.sql("""
                SELECT id, title, content, link, user_id, is_read, created_at
                FROM notifications WHERE user_id = ? ORDER BY created_at DESC
                """)
                .param(userId)
                .query((rs, i) -> {
                    Notification n = new Notification();
                    n.setId(rs.getString("id"));
                    n.setTitle(rs.getString("title"));
                    n.setContent(rs.getString("content"));
                    n.setLink(rs.getString("link"));
                    n.setUserId(rs.getString("user_id"));
                    n.setIsRead(rs.getInt("is_read"));
                    Timestamp c = rs.getTimestamp("created_at");
                    n.setCreatedAt(c == null ? null : new Date(c.getTime()));
                    return n;
                })
                .list();
        return list.stream().map(n -> NotificationDto.of(n, owner)).toList();
    }

    public void markAsRead(String id, String userId) {
        jdbc.sql("UPDATE notifications SET is_read = 1 WHERE id = ? AND user_id = ?")
                .params(id, userId).update();
    }

    public void markAllAsRead(String userId) {
        jdbc.sql("UPDATE notifications SET is_read = 1 WHERE user_id = ?")
                .param(userId).update();
    }

    public void deleteNotification(String id, String userId) {
        jdbc.sql("DELETE FROM notifications WHERE id = ? AND user_id = ?")
                .params(id, userId).update();
    }

    public long getUnreadCount(String userId) {
        Long n = jdbc.sql("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0")
                .param(userId).query(Long.class).single();
        return n == null ? 0 : n;
    }
}
