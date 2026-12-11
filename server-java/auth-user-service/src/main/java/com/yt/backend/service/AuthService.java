package com.yt.backend.service;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.auth.BanList;
import com.yt.backend.auth.UserBans;
import com.yt.backend.common.ApiException;
import com.yt.backend.dto.ErrorResponse;
import com.yt.backend.dto.auth.RegisterRequest;
import com.yt.backend.dto.auth.UserSummary;
import com.yt.backend.entity.EmailVerification;
import com.yt.backend.entity.User;
import com.yt.backend.internal.InternalEventClient;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Date;
import java.util.UUID;

/** Dang nhap, dang ky (kem ma xac minh email), dang nhap Google — PostgreSQL `auth_db` */
@Service
public class AuthService {

    public static final int REGISTER_CODE_EXPIRES_MINUTES = 10;
    private static final int REGISTER_CODE_MAX_ATTEMPTS = 5;
    private static final int REGISTER_CODE_RESEND_SECONDS = 60;

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final InternalEventClient events;
    private final SecureRandom random = new SecureRandom();

    public AuthService(JdbcClient jdbc, PasswordEncoder encoder, InternalEventClient events) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.events = events;
    }

    public static AuthUser toAuthUser(User user) {
        return new AuthUser(user.getId(), user.getEmail(), user.getUsername(), user.getRole());
    }

    static User mapUser(ResultSet rs, int rowNum) throws SQLException {
        User u = new User();
        u.setId(rs.getString("id"));
        u.setUsername(rs.getString("username"));
        u.setEmail(rs.getString("email"));
        u.setPassword(rs.getString("password"));
        u.setRole(rs.getString("role"));
        u.setAvatar(rs.getString("avatar"));
        u.setBanner(rs.getString("banner"));
        u.setGoogleId(rs.getString("google_id"));
        Timestamp created = rs.getTimestamp("created_at");
        u.setCreatedAt(created == null ? null : new Date(created.getTime()));
        Timestamp bannedUntil = rs.getTimestamp("banned_until");
        u.setBannedUntil(bannedUntil == null ? null : new Date(bannedUntil.getTime()));
        u.setBanReason(rs.getString("ban_reason"));
        return u;
    }

    private User findByEmailIgnoreCase(String email) {
        if (email == null || email.isBlank()) return null;
        return jdbc.sql("SELECT * FROM users WHERE LOWER(email) = LOWER(?) LIMIT 1")
                .param(email)
                .query(AuthService::mapUser)
                .optional()
                .orElse(null);
    }

    private boolean existsByUsernameIgnoreCase(String username) {
        Integer n = jdbc.sql("SELECT 1 FROM users WHERE LOWER(username) = LOWER(?) LIMIT 1")
                .param(username)
                .query(Integer.class)
                .optional()
                .orElse(null);
        return n != null;
    }

    public User login(String email, String password) {
        User user = findByEmailIgnoreCase(email);
        if (user == null || !user.hasPassword() || !encoder.matches(password, user.getPassword())) {
            throw new ApiException(401, "Email hoặc mật khẩu không đúng");
        }
        BanList.Ban ban = UserBans.activeBan(user);
        if (ban != null) {
            throw new ApiException(403, new ErrorResponse(false, "ACCOUNT_BANNED", BanList.banMessage(ban), null, ban.until()));
        }
        return user;
    }

    public User findActiveUser(String userId) {
        if (userId == null) return null;
        return jdbc.sql("SELECT * FROM users WHERE id = ? LIMIT 1")
                .param(userId)
                .query(AuthService::mapUser)
                .optional()
                .orElse(null);
    }

    // ==================== MA XAC MINH EMAIL ====================

    private EmailVerification findVerification(String email) {
        return jdbc.sql("SELECT email, code_hash, attempts, created_at, expires_at FROM email_verifications WHERE email = ?")
                .param(email)
                .query((rs, i) -> {
                    EmailVerification ev = new EmailVerification();
                    ev.setEmail(rs.getString("email"));
                    ev.setCodeHash(rs.getString("code_hash"));
                    ev.setAttempts(rs.getInt("attempts"));
                    Timestamp c = rs.getTimestamp("created_at");
                    ev.setCreatedAt(c == null ? null : new Date(c.getTime()));
                    Timestamp e = rs.getTimestamp("expires_at");
                    ev.setExpiresAt(e == null ? null : new Date(e.getTime()));
                    return ev;
                })
                .optional()
                .orElse(null);
    }

    public String createRegisterCode(String email) {
        if (findByEmailIgnoreCase(email) != null) throw ApiException.conflict("Email đã tồn tại");

        EmailVerification recent = findVerification(email);
        if (recent != null && recent.getCreatedAt() != null) {
            long age = Math.floorDiv(System.currentTimeMillis() - recent.getCreatedAt().getTime(), 1000L);
            if (age < REGISTER_CODE_RESEND_SECONDS) {
                long retryAfter = REGISTER_CODE_RESEND_SECONDS - age;
                throw new ApiException(429, new ErrorResponse(false, null,
                        "Vui lòng đợi " + retryAfter + "s rồi gửi lại mã", retryAfter, null));
            }
        }

        String code = String.valueOf(100000 + random.nextInt(900000));
        long now = System.currentTimeMillis();
        jdbc.sql("""
                INSERT INTO email_verifications (email, code_hash, attempts, created_at, expires_at)
                VALUES (?, ?, 0, ?, ?)
                ON CONFLICT (email) DO UPDATE SET
                    code_hash = EXCLUDED.code_hash,
                    attempts = 0,
                    created_at = EXCLUDED.created_at,
                    expires_at = EXCLUDED.expires_at
                """)
                .params(email, encoder.encode(code), new Timestamp(now), new Timestamp(now + REGISTER_CODE_EXPIRES_MINUTES * 60_000L))
                .update();
        return code;
    }

    public void discardRegisterCode(String email) {
        if (email != null) {
            jdbc.sql("DELETE FROM email_verifications WHERE email = ?").param(email).update();
        }
    }

    private void checkRegisterCode(String email, String code) {
        EmailVerification record = findVerification(email);
        if (record == null) throw ApiException.badRequest("Chưa gửi mã xác minh tới email này. Vui lòng bấm \"Gửi mã\".");
        if (record.getExpiresAt() == null || !record.getExpiresAt().after(new Date())) {
            throw ApiException.badRequest("Mã xác minh đã hết hạn. Vui lòng gửi lại mã.");
        }
        int attempts = record.getAttempts() == null ? 0 : record.getAttempts();
        if (attempts >= REGISTER_CODE_MAX_ATTEMPTS) throw ApiException.badRequest("Bạn đã nhập sai quá nhiều lần. Vui lòng gửi lại mã.");

        if (record.getCodeHash() == null || !encoder.matches(code, record.getCodeHash())) {
            jdbc.sql("UPDATE email_verifications SET attempts = attempts + 1 WHERE email = ?").param(email).update();
            throw ApiException.badRequest("Mã xác minh không đúng. Còn " + (REGISTER_CODE_MAX_ATTEMPTS - attempts - 1) + " lần thử.");
        }
    }

    // ==================== DANG KY ====================

    public UserSummary register(RegisterRequest req, String avatar) {
        String username = req.username().trim();
        if (findByEmailIgnoreCase(req.email()) != null) throw ApiException.conflict("Email đã tồn tại");
        if (existsByUsernameIgnoreCase(username)) throw ApiException.conflict("Username đã tồn tại");

        checkRegisterCode(req.email(), req.code());

        User user = new User();
        user.setId(UUID.randomUUID().toString());
        user.setUsername(username);
        user.setEmail(req.email());
        user.setPassword(encoder.encode(req.password()));
        user.setRole(User.ROLE_USER);
        user.setAvatar(avatar);
        user.setCreatedAt(new Date());
        insertUser(user);
        events.ensureUserLibrary(user.getId(), user.getUsername());

        discardRegisterCode(req.email());
        return UserSummary.from(user);
    }

    private void insertUser(User u) {
        jdbc.sql("""
                INSERT INTO users (id, username, email, password, role, avatar, banner, google_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .params(u.getId(), u.getUsername(), u.getEmail(), u.getPassword(),
                        u.getRole() == null ? User.ROLE_USER : u.getRole(),
                        u.getAvatar(), u.getBanner(), u.getGoogleId(),
                        new Timestamp(u.getCreatedAt() == null ? System.currentTimeMillis() : u.getCreatedAt().getTime()))
                .update();
    }

    // ==================== GOOGLE ====================

    public User loginWithGoogle(String sub, String email, boolean emailVerified, String name, String picture) {
        if (sub == null || sub.isEmpty() || email == null || email.isEmpty() || !emailVerified) return null;

        User user = jdbc.sql("SELECT * FROM users WHERE google_id = ? LIMIT 1")
                .param(sub).query(AuthService::mapUser).optional().orElse(null);
        if (user != null) return user;

        user = findByEmailIgnoreCase(email);
        if (user != null) {
            jdbc.sql("UPDATE users SET google_id = ? WHERE id = ?").params(sub, user.getId()).update();
            user.setGoogleId(sub);
            return user;
        }

        user = new User();
        user.setId(UUID.randomUUID().toString());
        user.setEmail(email);
        user.setUsername(uniqueUsername(name != null && !name.isEmpty() ? name : email.split("@")[0]));
        user.setRole(User.ROLE_USER);
        user.setAvatar(picture != null && !picture.isEmpty() ? picture : "/default-avatar.png");
        user.setGoogleId(sub);
        user.setCreatedAt(new Date());
        insertUser(user);
        events.ensureUserLibrary(user.getId(), user.getUsername());
        return user;
    }

    private String uniqueUsername(String base) {
        String trimmed = base.trim();
        String name = trimmed.isEmpty() ? "user" : trimmed.substring(0, Math.min(40, trimmed.length()));
        if (!existsByUsernameIgnoreCase(name)) return name;
        for (int i = 0; i < 10; i++) {
            String candidate = name + (1000 + random.nextInt(9000));
            if (!existsByUsernameIgnoreCase(candidate)) return candidate;
        }
        return name + UUID.randomUUID().toString().substring(0, 8);
    }
}
