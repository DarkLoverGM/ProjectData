package com.yt.backend.service;

import com.yt.backend.common.ApiException;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.MessageResponse;
import com.yt.backend.entity.PasswordReset;
import com.yt.backend.entity.User;
import com.yt.backend.entity.UserReport;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/** Thong tin user, doi mat khau, OTP quen mat khau, chan / bao cao user — PostgreSQL `auth_db` */
@Service
public class UserService {

    public static final int OTP_EXPIRES_MINUTES = 5;
    private static final int OTP_MAX_ATTEMPTS = 5;

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();

    public UserService(JdbcClient jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    public record Otp(String userId, String code) {}

    // ================================================================
    //  USER LOOKUP
    // ================================================================

    public User findUserByEmail(String email) {
        if (email == null || email.isEmpty()) return null;
        return jdbc.sql("SELECT * FROM users WHERE LOWER(email) = LOWER(?) LIMIT 1")
                .param(email)
                .query(AuthService::mapUser)
                .optional()
                .orElse(null);
    }

    public User findUserById(String userId) {
        if (userId == null) return null;
        return jdbc.sql("SELECT * FROM users WHERE id = ? LIMIT 1")
                .param(userId)
                .query(AuthService::mapUser)
                .optional()
                .orElse(null);
    }

    public User requireUser(String userId) {
        User user = findUserById(userId);
        if (user == null) throw ApiException.notFound("Người dùng không tồn tại");
        return user;
    }

    public long countFollowers(String userId) {
        Long n = jdbc.sql("SELECT COUNT(*) FROM followers WHERE following_id = ?")
                .param(userId)
                .query(Long.class)
                .single();
        return n == null ? 0 : n;
    }

    // ================================================================
    //  PROFILE UPDATE
    // ================================================================

    private boolean existsUsernameOther(String username, String excludeId) {
        Integer n = jdbc.sql("SELECT 1 FROM users WHERE LOWER(username) = LOWER(?) AND id <> ? LIMIT 1")
                .params(username, excludeId)
                .query(Integer.class)
                .optional()
                .orElse(null);
        return n != null;
    }

    private boolean existsEmailOther(String email, String excludeId) {
        Integer n = jdbc.sql("SELECT 1 FROM users WHERE LOWER(email) = LOWER(?) AND id <> ? LIMIT 1")
                .params(email, excludeId)
                .query(Integer.class)
                .optional()
                .orElse(null);
        return n != null;
    }

    public void updateProfile(String userId, String username, String email, String avatar, String banner) {
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (username != null && !username.isBlank()) {
            String u = username.trim();
            if (existsUsernameOther(u, userId)) throw ApiException.conflict("Username đã tồn tại");
            sets.add("username = ?");
            params.add(u);
        }
        if (email != null && !email.isBlank()) {
            String e = email.trim();
            if (existsEmailOther(e, userId)) throw ApiException.conflict("Email đã tồn tại");
            sets.add("email = ?");
            params.add(e);
        }
        if (avatar != null && !avatar.isEmpty()) {
            sets.add("avatar = ?");
            params.add(avatar);
        }
        if (banner != null && !banner.isEmpty()) {
            sets.add("banner = ?");
            params.add(banner);
        }
        if (!sets.isEmpty()) {
            params.add(userId);
            jdbc.sql("UPDATE users SET " + String.join(", ", sets) + " WHERE id = ?")
                    .params(params)
                    .update();
        }
    }

    public void checkProfileConflicts(String userId, String username, String email) {
        if (username != null && !username.isBlank() && existsUsernameOther(username.trim(), userId)) {
            throw ApiException.conflict("Username đã tồn tại");
        }
        if (email != null && !email.isBlank() && existsEmailOther(email.trim(), userId)) {
            throw ApiException.conflict("Email đã tồn tại");
        }
    }

    // ================================================================
    //  PASSWORD
    // ================================================================

    public void changePassword(String userId, String oldPassword, String newPassword) {
        User user = findUserById(userId);
        if (user == null) throw ApiException.notFound("Người dùng không tồn tại");
        if (!user.hasPassword()) {
            throw ApiException.forbidden("Tài khoản đăng nhập bằng Google chưa có mật khẩu, hãy dùng Quên mật khẩu để đặt");
        }
        if (oldPassword == null || !encoder.matches(oldPassword, user.getPassword())) {
            throw ApiException.forbidden("Mật khẩu cũ không đúng");
        }
        jdbc.sql("UPDATE users SET password = ? WHERE id = ?")
                .params(encoder.encode(newPassword), userId)
                .update();
    }

    public void resetPassword(String userId, String newPassword) {
        jdbc.sql("UPDATE users SET password = ? WHERE id = ?")
                .params(encoder.encode(newPassword), userId)
                .update();
        jdbc.sql("DELETE FROM password_resets WHERE user_id = ?").param(userId).update();
    }

    // ================================================================
    //  OTP
    // ================================================================

    public Otp createOTP(String email) {
        User user = findUserByEmail(email);
        if (user == null) return null;

        String code = String.valueOf(100000 + random.nextInt(900000));
        long now = System.currentTimeMillis();
        jdbc.sql("DELETE FROM password_resets WHERE user_id = ?").param(user.getId()).update();
        jdbc.sql("""
                INSERT INTO password_resets (id, user_id, otp_hash, attempts, verified, created_at, expires_at)
                VALUES (?, ?, ?, 0, 0, ?, ?)
                """)
                .params(MongoUtils.uuid(), user.getId(), encoder.encode(code),
                        new Timestamp(now), new Timestamp(now + OTP_EXPIRES_MINUTES * 60_000L))
                .update();
        return new Otp(user.getId(), code);
    }

    private PasswordReset latestOTP(String email) {
        User user = findUserByEmail(email);
        if (user == null) return null;
        return jdbc.sql("""
                SELECT id, user_id, otp_hash, attempts, verified, created_at, expires_at
                FROM password_resets WHERE user_id = ? ORDER BY created_at DESC LIMIT 1
                """)
                .param(user.getId())
                .query((rs, i) -> {
                    PasswordReset r = new PasswordReset();
                    r.setId(rs.getString("id"));
                    r.setUserId(rs.getString("user_id"));
                    r.setOtpHash(rs.getString("otp_hash"));
                    r.setAttempts(rs.getInt("attempts"));
                    r.setVerified(rs.getInt("verified"));
                    Timestamp c = rs.getTimestamp("created_at");
                    r.setCreatedAt(c == null ? null : new Date(c.getTime()));
                    Timestamp e = rs.getTimestamp("expires_at");
                    r.setExpiresAt(e == null ? null : new Date(e.getTime()));
                    return r;
                })
                .optional()
                .orElse(null);
    }

    private static boolean expired(PasswordReset r) {
        return r.getExpiresAt() == null || !r.getExpiresAt().after(new Date());
    }

    public MessageResponse verifyOTP(String email, String otp) {
        PasswordReset record = latestOTP(email);
        if (record == null) throw ApiException.badRequest("Không tìm thấy OTP. Vui lòng yêu cầu mã mới.");
        if (expired(record)) throw ApiException.badRequest("OTP đã hết hạn.");

        int attempts = record.getAttempts() == null ? 0 : record.getAttempts();
        if (attempts >= OTP_MAX_ATTEMPTS) throw ApiException.badRequest("Bạn đã nhập sai quá nhiều lần. Vui lòng yêu cầu mã mới.");

        if (record.getOtpHash() == null || !encoder.matches(otp, record.getOtpHash())) {
            jdbc.sql("UPDATE password_resets SET attempts = attempts + 1 WHERE id = ?").param(record.getId()).update();
            throw ApiException.badRequest("OTP không đúng. Còn " + (OTP_MAX_ATTEMPTS - attempts - 1) + " lần thử.");
        }
        jdbc.sql("UPDATE password_resets SET verified = 1 WHERE id = ?").param(record.getId()).update();
        return MessageResponse.ok("OTP hợp lệ. Bạn có thể đổi mật khẩu.");
    }

    public String requireVerifiedOTP(String email) {
        PasswordReset record = latestOTP(email);
        if (record == null || record.getVerified() == null || record.getVerified() == 0) {
            throw ApiException.forbidden("OTP chưa được xác minh.");
        }
        if (expired(record)) throw ApiException.badRequest("Phiên đặt lại mật khẩu đã hết hạn. Vui lòng yêu cầu mã mới.");
        return record.getUserId();
    }

    // ================================================================
    //  BLOCKED USERS & REPORT USER
    // ================================================================

    public List<String> getBlockedUsers(String userId) {
        return jdbc.sql("SELECT blocked_id FROM blocked_users WHERE user_id = ?")
                .param(userId)
                .query(String.class)
                .list();
    }

    public MessageResponse blockUser(String userId, String blockedId) {
        if (Objects.equals(userId, blockedId)) throw ApiException.badRequest("Không thể tự chặn chính mình");
        User target = findUserById(blockedId);
        if (target == null) throw ApiException.notFound("Không tìm thấy người dùng");

        jdbc.sql("""
                INSERT INTO blocked_users (user_id, blocked_id, created_at)
                VALUES (?, ?, NOW())
                ON CONFLICT (user_id, blocked_id) DO NOTHING
                """)
                .params(userId, blockedId)
                .update();
        return MessageResponse.ok("Sẽ không đề xuất video của " + target.getUsername() + " nữa");
    }

    public MessageResponse unblockUser(String userId, String blockedId) {
        jdbc.sql("DELETE FROM blocked_users WHERE user_id = ? AND blocked_id = ?")
                .params(userId, blockedId)
                .update();
        return MessageResponse.ok("Đã đề xuất lại video của người dùng này");
    }

    public UserReport reportUser(String reporterId, String reportedId, String reason, String detail) {
        if (Objects.equals(reporterId, reportedId)) throw ApiException.badRequest("Không thể tự báo cáo chính mình");
        if (findUserById(reportedId) == null) throw ApiException.notFound("Không tìm thấy người dùng");

        Integer exists = jdbc.sql("""
                SELECT 1 FROM user_reports
                WHERE reporter = ? AND reported_user = ? AND status = 'pending' AND comment_id IS NULL
                LIMIT 1
                """)
                .params(reporterId, reportedId)
                .query(Integer.class)
                .optional()
                .orElse(null);
        if (exists != null) {
            throw ApiException.conflict("Bạn đã báo cáo người dùng này, vui lòng chờ xử lý");
        }

        UserReport report = new UserReport();
        report.setId(MongoUtils.uuid());
        report.setReportedUser(reportedId);
        report.setReporter(reporterId);
        report.setReason(reason.length() > 255 ? reason.substring(0, 255) : reason);
        report.setDetail(detail == null ? "" : detail);
        report.setCreatedAt(new Date());
        report.setStatus("pending");

        jdbc.sql("""
                INSERT INTO user_reports (id, comment_id, reported_user, reporter, reason, detail, status, created_at)
                VALUES (?, NULL, ?, ?, ?, ?, 'pending', ?)
                """)
                .params(report.getId(), report.getReportedUser(), report.getReporter(),
                        report.getReason(), report.getDetail(), new Timestamp(report.getCreatedAt().getTime()))
                .update();
        return report;
    }
}
