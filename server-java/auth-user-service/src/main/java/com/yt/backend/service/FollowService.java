package com.yt.backend.service;

import com.yt.backend.common.ApiException;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.MessageResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;

/** Theo doi kenh (table followers) — PostgreSQL `auth_db` */
@Service
public class FollowService {

    private final JdbcClient jdbc;
    private final NotificationService notifications;

    public FollowService(JdbcClient jdbc, NotificationService notifications) {
        this.jdbc = jdbc;
        this.notifications = notifications;
    }

    public MessageResponse follow(String followerId, String followingId) {
        if (followerId.equals(followingId)) throw ApiException.badRequest("Không thể tự follow chính mình");
        Integer targetExists = jdbc.sql("SELECT 1 FROM users WHERE id = ? LIMIT 1")
                .param(followingId).query(Integer.class).optional().orElse(null);
        if (targetExists == null) throw ApiException.notFound("User not found");

        String insertedId = jdbc.sql("""
                INSERT INTO followers (id, follower_id, following_id, created_at)
                VALUES (?, ?, ?, NOW())
                ON CONFLICT (follower_id, following_id) DO NOTHING
                RETURNING id
                """)
                .params(MongoUtils.uuid(), followerId, followingId)
                .query(String.class)
                .optional()
                .orElse(null);

        if (insertedId != null) {
            String name = jdbc.sql("SELECT username FROM users WHERE id = ? LIMIT 1")
                    .param(followerId).query(String.class).optional().orElse("Ai đó");
            notifications.send(followingId, "Người theo dõi mới", name + " đã theo dõi kênh của bạn", "/user/" + followerId);
        }
        return MessageResponse.ok("Followed successfully");
    }

    public MessageResponse unfollow(String followerId, String followingId) {
        jdbc.sql("DELETE FROM followers WHERE follower_id = ? AND following_id = ?")
                .params(followerId, followingId).update();
        return MessageResponse.ok("Unfollowed successfully");
    }

    public boolean isFollowing(String followerId, String followingId) {
        Integer n = jdbc.sql("SELECT 1 FROM followers WHERE follower_id = ? AND following_id = ? LIMIT 1")
                .params(followerId, followingId).query(Integer.class).optional().orElse(null);
        return n != null;
    }

    public List<String> getFollowingIds(String userId) {
        return jdbc.sql("SELECT DISTINCT following_id FROM followers WHERE follower_id = ?")
                .param(userId).query(String.class).list();
    }

    public long countFollowers(String userId) {
        Long n = jdbc.sql("SELECT COUNT(*) FROM followers WHERE following_id = ?")
                .param(userId).query(Long.class).single();
        return n == null ? 0 : n;
    }
}
