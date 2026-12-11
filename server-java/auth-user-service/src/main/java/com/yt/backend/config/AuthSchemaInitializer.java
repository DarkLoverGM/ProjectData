package com.yt.backend.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.auth.BanList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import com.yt.backend.db.SchemaMigrator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Initializes PostgreSQL relational schema for `auth_db` on startup, provides BanLoader for BanList,
 * and imports demo JSONL seed data + media zip when the `users` table is empty.
 */
@Component
public class AuthSchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(AuthSchemaInitializer.class);

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final AppPaths paths;
    private final boolean seedEnabled;
    private final SchemaMigrator schema;

    public AuthSchemaInitializer(JdbcClient jdbc, ObjectMapper mapper, AppPaths paths,
                                 @Value("${app.seed.enabled:true}") boolean seedEnabled,
                                 @Value("${spring.datasource.url}") String dbUrl,
                                 @Value("${app.db.owner.username:}") String ownerUser,
                                 @Value("${app.db.owner.password:}") String ownerPassword) {
        this.schema = SchemaMigrator.create(jdbc, dbUrl, ownerUser, ownerPassword);
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.paths = paths;
        this.seedEnabled = seedEnabled;
    }

    @Bean
    public BanList.BanLoader pgBanLoader() {
        return () -> {
            Map<String, Long> out = new LinkedHashMap<>();
            jdbc.sql("SELECT id, banned_until FROM users WHERE banned_until IS NOT NULL AND banned_until > NOW()")
                    .query(rs -> {
                        String id = rs.getString("id");
                        Timestamp ts = rs.getTimestamp("banned_until");
                        if (id != null && ts != null) out.put(id, ts.getTime());
                    });
            return out;
        };
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(-10)
    public void init() {
        createTables();
        if (seedEnabled) {
            seedIfEmpty();
            extractMedia();
        }
    }

    private void createTables() {
        List<String> ddl = List.of(
                """
                CREATE TABLE IF NOT EXISTS users (
                    id VARCHAR(64) PRIMARY KEY,
                    username VARCHAR(120) NOT NULL,
                    email VARCHAR(255) NOT NULL,
                    password TEXT,
                    role VARCHAR(32) NOT NULL DEFAULT 'user',
                    avatar TEXT,
                    banner TEXT,
                    google_id VARCHAR(128),
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    banned_until TIMESTAMPTZ,
                    ban_reason TEXT
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_users_email_lower ON users (LOWER(email))",
                "CREATE INDEX IF NOT EXISTS idx_users_username_lower ON users (LOWER(username))",
                "CREATE UNIQUE INDEX IF NOT EXISTS uq_users_google_id ON users (google_id) WHERE google_id IS NOT NULL",
                "CREATE INDEX IF NOT EXISTS idx_users_banned_until ON users (banned_until) WHERE banned_until IS NOT NULL",
                "CREATE INDEX IF NOT EXISTS idx_users_created_at ON users (created_at DESC)",
                """
                CREATE TABLE IF NOT EXISTS followers (
                    id VARCHAR(64) PRIMARY KEY,
                    follower_id VARCHAR(64) NOT NULL,
                    following_id VARCHAR(64) NOT NULL,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    CONSTRAINT uq_followers_pair UNIQUE (follower_id, following_id)
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_followers_following ON followers (following_id)",
                "CREATE INDEX IF NOT EXISTS idx_followers_follower ON followers (follower_id)",
                """
                CREATE TABLE IF NOT EXISTS blocked_users (
                    user_id VARCHAR(64) NOT NULL,
                    blocked_id VARCHAR(64) NOT NULL,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    PRIMARY KEY (user_id, blocked_id)
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_blocked_users_blocked ON blocked_users (blocked_id)",
                """
                CREATE TABLE IF NOT EXISTS notifications (
                    id VARCHAR(64) PRIMARY KEY,
                    user_id VARCHAR(64) NOT NULL,
                    title VARCHAR(255) NOT NULL DEFAULT '',
                    content TEXT NOT NULL DEFAULT '',
                    link TEXT,
                    is_read INT NOT NULL DEFAULT 0,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON notifications (user_id, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_notifications_user_unread ON notifications (user_id, is_read)",
                """
                CREATE TABLE IF NOT EXISTS push_tokens (
                    token TEXT PRIMARY KEY,
                    user_id VARCHAR(64) NOT NULL,
                    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_push_tokens_user ON push_tokens (user_id)",
                """
                CREATE TABLE IF NOT EXISTS password_resets (
                    id VARCHAR(64) PRIMARY KEY,
                    user_id VARCHAR(64) NOT NULL,
                    otp_hash TEXT NOT NULL,
                    attempts INT NOT NULL DEFAULT 0,
                    verified INT NOT NULL DEFAULT 0,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    expires_at TIMESTAMPTZ NOT NULL
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_password_resets_user_created ON password_resets (user_id, created_at DESC)",
                """
                CREATE TABLE IF NOT EXISTS email_verifications (
                    email VARCHAR(255) PRIMARY KEY,
                    code_hash TEXT NOT NULL,
                    attempts INT NOT NULL DEFAULT 0,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    expires_at TIMESTAMPTZ NOT NULL
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS user_reports (
                    id VARCHAR(64) PRIMARY KEY,
                    comment_id VARCHAR(64),
                    reported_user VARCHAR(64) NOT NULL,
                    reporter VARCHAR(64) NOT NULL,
                    reason VARCHAR(255) NOT NULL,
                    detail TEXT NOT NULL DEFAULT '',
                    status VARCHAR(32) NOT NULL DEFAULT 'pending',
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    resolved_at TIMESTAMPTZ
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_user_reports_reporter_target ON user_reports (reporter, reported_user, status)",
                "CREATE INDEX IF NOT EXISTS idx_user_reports_status_created ON user_reports (status, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_user_reports_reported_status ON user_reports (reported_user, status)"
        );
        // DDL chay bang tai khoan owner; tai khoan app chi co SELECT/INSERT/UPDATE (+ DELETE tren bang cho phep)
        schema.migrate(ddl,
                /* deletable */ List.of("users", "followers", "blocked_users", "notifications", "push_tokens", "password_resets", "email_verifications", "user_reports"),
                /* appendOnly */ List.of());
        log.info("[auth_db] PostgreSQL schema verified (8 tables: users, followers, blocked_users, notifications, push_tokens, password_resets, email_verifications, user_reports)");
    }

    private void seedIfEmpty() {
        Long count = jdbc.sql("SELECT COUNT(*) FROM users").query(Long.class).single();
        if (count != null && count > 0) return;

        Path seedDir = resolveSeedDir();
        if (seedDir == null) return;

        int u = seedUsers(seedDir.resolve("users.jsonl"));
        int f = seedFollowers(seedDir.resolve("followers.jsonl"));
        int b = seedBlocked(seedDir.resolve("blocked_users.jsonl"));
        int n = seedNotifications(seedDir.resolve("notifications.jsonl"));
        int r = seedReports(seedDir.resolve("reports.jsonl"));
        if (u + f + b + n + r > 0) {
            log.info("[auth_db] Seeded PostgreSQL from JSONL: {} users, {} followers, {} blocked, {} notifications, {} reports",
                    u, f, b, n, r);
        }
    }

    private void extractMedia() {
        Path seedDir = resolveSeedDir();
        if (seedDir == null) return;
        Path zip = seedDir.resolve("seed-media.zip");
        if (!Files.isRegularFile(zip)) return;
        Path uploads = paths.uploads();
        int extracted = 0;
        try (ZipFile z = new ZipFile(zip.toFile())) {
            Enumeration<? extends ZipEntry> entries = z.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.isDirectory()) continue;
                Path target = uploads.resolve(e.getName()).normalize();
                if (!target.startsWith(uploads) || Files.exists(target)) continue;
                Files.createDirectories(target.getParent());
                try (InputStream in = z.getInputStream(e)) {
                    Files.copy(in, target);
                }
                extracted++;
            }
            if (extracted > 0) log.info("[auth_db] Extracted {} media files into {}", extracted, uploads);
        } catch (IOException e) {
            log.warn("[auth_db] Media zip extraction failed: {}", e.getMessage());
        }
    }

    private Path resolveSeedDir() {
        for (Path candidate : List.of(
                paths.root().resolve("server-java/seed"),
                Path.of("/app/server-java/seed"),
                Path.of("server-java/seed"),
                Path.of("seed"))) {
            if (Files.isDirectory(candidate)) return candidate;
        }
        return null;
    }

    private int seedUsers(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode doc = mapper.readTree(line);
                String id = text(doc, "id");
                if (id == null) continue;
                jdbc.sql("""
                        INSERT INTO users (id, username, email, password, role, avatar, banner, google_id, created_at, banned_until, ban_reason)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """)
                        .params(
                                id,
                                textOr(doc, "username", "user"),
                                textOr(doc, "email", id + "@local"),
                                text(doc, "password"),
                                textOr(doc, "role", "user"),
                                text(doc, "avatar"),
                                text(doc, "banner"),
                                text(doc, "google_id"),
                                tsOrNow(doc, "created_at"),
                                tsOrNull(doc, "banned_until"),
                                text(doc, "ban_reason"))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[auth_db] Seed users.jsonl failed: {}", e.getMessage());
        }
        return n;
    }

    private int seedFollowers(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode doc = mapper.readTree(line);
                String followerId = text(doc, "follower_id");
                String followingId = text(doc, "following_id");
                if (followerId == null || followingId == null) continue;
                String id = textOr(doc, "id", UUID.randomUUID().toString());
                jdbc.sql("""
                        INSERT INTO followers (id, follower_id, following_id, created_at)
                        VALUES (?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """)
                        .params(id, followerId, followingId, tsOrNow(doc, "created_at"))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[auth_db] Seed followers.jsonl failed: {}", e.getMessage());
        }
        return n;
    }

    private int seedBlocked(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode doc = mapper.readTree(line);
                String userId = text(doc, "user_id");
                String blockedId = text(doc, "blocked_id");
                if (userId == null || blockedId == null) continue;
                jdbc.sql("""
                        INSERT INTO blocked_users (user_id, blocked_id, created_at)
                        VALUES (?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """)
                        .params(userId, blockedId, tsOrNow(doc, "created_at"))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[auth_db] Seed blocked_users.jsonl failed: {}", e.getMessage());
        }
        return n;
    }

    private int seedNotifications(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode doc = mapper.readTree(line);
                String id = text(doc, "id");
                String userId = text(doc, "user_id");
                if (id == null || userId == null) continue;
                jdbc.sql("""
                        INSERT INTO notifications (id, user_id, title, content, link, is_read, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """)
                        .params(
                                id,
                                userId,
                                textOr(doc, "title", ""),
                                textOr(doc, "content", ""),
                                text(doc, "link"),
                                doc.has("is_read") ? doc.get("is_read").asInt(0) : 0,
                                tsOrNow(doc, "created_at"))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[auth_db] Seed notifications.jsonl failed: {}", e.getMessage());
        }
        return n;
    }

    private int seedReports(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode doc = mapper.readTree(line);
                String id = text(doc, "id");
                String reported = text(doc, "reported_user");
                String reporter = text(doc, "reporter");
                if (id == null || reported == null || reporter == null) continue;
                jdbc.sql("""
                        INSERT INTO user_reports (id, comment_id, reported_user, reporter, reason, detail, status, created_at, resolved_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """)
                        .params(
                                id,
                                text(doc, "comment_id"),
                                reported,
                                reporter,
                                textOr(doc, "reason", "other"),
                                textOr(doc, "detail", ""),
                                textOr(doc, "status", "pending"),
                                tsOrNow(doc, "created_at"),
                                tsOrNull(doc, "resolved_at"))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[auth_db] Seed reports.jsonl failed: {}", e.getMessage());
        }
        return n;
    }

    private static String text(JsonNode doc, String key) {
        JsonNode n = doc.get(key);
        return n == null || n.isNull() ? null : n.asText();
    }

    private static String textOr(JsonNode doc, String key, String fallback) {
        String v = text(doc, key);
        return v == null ? fallback : v;
    }

    private static Timestamp tsOrNull(JsonNode doc, String key) {
        JsonNode n = doc.get(key);
        if (n == null || n.isNull()) return null;
        try {
            if (n.isObject() && n.has("$date")) {
                JsonNode d = n.get("$date");
                if (d.isNumber()) return new Timestamp(d.asLong());
                if (d.isTextual()) return Timestamp.from(Instant.parse(d.asText()));
            }
            if (n.isNumber()) return new Timestamp(n.asLong());
            if (n.isTextual()) return Timestamp.from(Instant.parse(n.asText()));
        } catch (Exception ignored) {}
        return null;
    }

    private static Timestamp tsOrNow(JsonNode doc, String key) {
        Timestamp ts = tsOrNull(doc, key);
        return ts != null ? ts : Timestamp.from(Instant.now());
    }
}
