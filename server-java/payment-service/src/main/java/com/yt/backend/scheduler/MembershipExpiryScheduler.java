package com.yt.backend.scheduler;

import com.yt.backend.internal.InternalEventClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.TimeZone;

/**
 * Lab 05 - Tác vụ định kỳ: nhắc hội viên sắp hết hạn (trong 3 ngày tới).
 * Thông báo được gửi bất đồng bộ qua Redis Stream stream:notifications tới auth-user-service.
 * eventId = membership-expiry:{membershipId}:{ngày hết hạn} nên chạy lại nhiều lần cũng chỉ tạo 1 thông báo.
 */
@Component
public class MembershipExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(MembershipExpiryScheduler.class);

    private final JdbcClient jdbc;
    private final InternalEventClient events;

    public MembershipExpiryScheduler(JdbcClient jdbc, InternalEventClient events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    record Expiring(String id, String userId, String channelId, Timestamp expiresAt) {}

    /** Mặc định chạy lúc 08:00 mỗi ngày (giờ Việt Nam); đổi bằng MEMBERSHIP_REMINDER_CRON. */
    @Scheduled(cron = "${app.membership.reminder-cron:${MEMBERSHIP_REMINDER_CRON:0 0 8 * * *}}", zone = "Asia/Ho_Chi_Minh")
    public void remindExpiringMemberships() {
        int sent = runOnce();
        log.info("[scheduler] Nhắc gia hạn hội viên: đã gửi {} thông báo", sent);
    }

    public int runOnce() {
        List<Expiring> rows = jdbc.sql("""
                        SELECT id, user_id, channel_id, expires_at FROM memberships
                        WHERE expires_at > NOW() AND expires_at <= NOW() + INTERVAL '3 days'
                        """)
                .query((rs, i) -> new Expiring(rs.getString("id"), rs.getString("user_id"),
                        rs.getString("channel_id"), rs.getTimestamp("expires_at")))
                .list();

        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy");
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        for (Expiring m : rows) {
            String day = fmt.format(m.expiresAt());
            InternalEventClient.UserSummary channel = null;
            try {
                channel = events.fetchUserById(m.channelId()); // RestClient -> auth-user-service
            } catch (Exception e) {
                log.warn("[scheduler] Không lấy được thông tin kênh {}: {}", m.channelId(), e.getMessage());
            }
            String channelName = channel != null && channel.username() != null ? channel.username() : "kênh";
            events.sendNotification(
                    "membership-expiry:" + m.id() + ":" + day,
                    m.userId(),
                    "Hội viên sắp hết hạn",
                    "Gói hội viên của bạn tại " + channelName + " sẽ hết hạn ngày " + day + ". Gia hạn để tiếp tục nhận quyền lợi.",
                    "/user/" + m.channelId());
        }
        return rows.size();
    }
}
