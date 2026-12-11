package com.yt.backend.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import com.yt.backend.db.SchemaMigrator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * Initializes PostgreSQL relational + JSONB schema for `payment_db` on startup
 * and imports demo seed JSONL records when tables are empty.
 */
@Component
public class PaymentSchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(PaymentSchemaInitializer.class);

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final AppPaths paths;
    private final boolean seedEnabled;
    private final SchemaMigrator schema;

    public PaymentSchemaInitializer(JdbcClient jdbc, ObjectMapper mapper, AppPaths paths,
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

    @EventListener(ApplicationReadyEvent.class)
    @Order(1)
    public void init() {
        createTables();
        if (seedEnabled) {
            seedIfEmpty();
        }
    }

    private void createTables() {
        List<String> ddl = List.of(
                """
                CREATE TABLE IF NOT EXISTS membership_tiers (
                    id VARCHAR(64) PRIMARY KEY,
                    channel_id VARCHAR(64) NOT NULL,
                    name VARCHAR(120) NOT NULL,
                    price BIGINT NOT NULL CHECK (price >= 0),
                    perks TEXT NOT NULL DEFAULT '',
                    active BOOLEAN NOT NULL DEFAULT TRUE,
                    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_tiers_channel_active ON membership_tiers (channel_id, active, price)",
                """
                CREATE TABLE IF NOT EXISTS memberships (
                    id VARCHAR(64) PRIMARY KEY,
                    user_id VARCHAR(64) NOT NULL,
                    channel_id VARCHAR(64) NOT NULL,
                    tier_id VARCHAR(64) REFERENCES membership_tiers(id) ON DELETE SET NULL,
                    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    expires_at TIMESTAMPTZ NOT NULL,
                    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    CONSTRAINT uq_memberships_user_channel UNIQUE (user_id, channel_id)
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_memberships_channel_exp ON memberships (channel_id, expires_at)",
                "CREATE INDEX IF NOT EXISTS idx_memberships_user_exp ON memberships (user_id, expires_at)",
                "CREATE INDEX IF NOT EXISTS idx_memberships_tier_exp ON memberships (tier_id, expires_at)",
                """
                CREATE TABLE IF NOT EXISTS orders (
                    id VARCHAR(64) PRIMARY KEY,
                    user_id VARCHAR(64) NOT NULL,
                    type VARCHAR(32) NOT NULL,
                    channel_id VARCHAR(64) NOT NULL,
                    video_id VARCHAR(64),
                    tier_id VARCHAR(64),
                    months INT NOT NULL DEFAULT 0,
                    amount BIGINT NOT NULL CHECK (amount >= 0),
                    message TEXT,
                    provider VARCHAR(32) NOT NULL,
                    provider_txn VARCHAR(128),
                    status VARCHAR(32) NOT NULL,
                    note TEXT,
                    comment_id VARCHAR(64),
                    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                    paid_at TIMESTAMPTZ
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_orders_user_created ON orders (user_id, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_orders_channel_status_paid ON orders (channel_id, status, paid_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_orders_status_created ON orders (status, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_orders_provider_txn ON orders (provider_txn) WHERE provider_txn IS NOT NULL"
        );
        // DDL chay bang tai khoan owner; tai khoan app chi co SELECT/INSERT/UPDATE (+ DELETE tren bang cho phep)
        schema.migrate(ddl,
                /* deletable */ List.of("memberships", "membership_tiers"),
                /* appendOnly */ List.of());
        log.info("[payment_db] PostgreSQL schema verified (membership_tiers, memberships, orders + JSONB)");
    }

    private void seedIfEmpty() {
        Long tierCount = jdbc.sql("SELECT COUNT(*) FROM membership_tiers").query(Long.class).single();
        Long orderCount = jdbc.sql("SELECT COUNT(*) FROM orders").query(Long.class).single();
        if ((tierCount != null && tierCount > 0) || (orderCount != null && orderCount > 0)) {
            return;
        }

        Path seedDir = resolveSeedDir();
        if (seedDir == null) return;

        int t = seedTiers(seedDir.resolve("membership_tiers.jsonl"));
        int m = seedMemberships(seedDir.resolve("memberships.jsonl"));
        int o = seedOrders(seedDir.resolve("orders.jsonl"));
        if (t + m + o > 0) {
            log.info("[payment_db] Seeded PostgreSQL from JSONL: {} tiers, {} memberships, {} orders", t, m, o);
        }
    }

    private Path resolveSeedDir() {
        List<Path> candidates = List.of(
                paths.root().resolve("server-java").resolve("seed"),
                Path.of("/app/server-java/seed"),
                Path.of("seed")
        );
        for (Path p : candidates) {
            if (Files.isDirectory(p)) return p;
        }
        return null;
    }

    private int seedTiers(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode j = mapper.readTree(line);
                jdbc.sql("""
                        INSERT INTO membership_tiers (id, channel_id, name, price, perks, active, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """)
                        .params(
                                text(j, "id"),
                                text(j, "channel_id"),
                                text(j, "name"),
                                j.path("price").asLong(0),
                                text(j, "perks"),
                                j.path("active").asBoolean(true),
                                ts(j.get("created_at"), Timestamp.from(Instant.now())),
                                ts(j.get("updated_at"), Timestamp.from(Instant.now())))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[payment_db] Seed membership_tiers skipped: {}", e.getMessage());
        }
        return n;
    }

    private int seedMemberships(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode j = mapper.readTree(line);
                jdbc.sql("""
                        INSERT INTO memberships (id, user_id, channel_id, tier_id, started_at, expires_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (user_id, channel_id) DO NOTHING
                        """)
                        .params(
                                text(j, "id"),
                                text(j, "user_id"),
                                text(j, "channel_id"),
                                nullableText(j, "tier_id"),
                                ts(j.get("started_at"), Timestamp.from(Instant.now())),
                                ts(j.get("expires_at"), Timestamp.from(Instant.now())),
                                ts(j.get("updated_at"), Timestamp.from(Instant.now())))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[payment_db] Seed memberships skipped: {}", e.getMessage());
        }
        return n;
    }

    private int seedOrders(Path file) {
        if (!Files.isRegularFile(file)) return 0;
        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode j = mapper.readTree(line);
                jdbc.sql("""
                        INSERT INTO orders (id, user_id, type, channel_id, video_id, tier_id, months, amount,
                                            message, provider, provider_txn, status, note, comment_id, created_at, paid_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """)
                        .params(
                                text(j, "id"),
                                text(j, "user_id"),
                                text(j, "type"),
                                text(j, "channel_id"),
                                nullableText(j, "video_id"),
                                nullableText(j, "tier_id"),
                                j.path("months").asInt(0),
                                j.path("amount").asLong(0),
                                nullableText(j, "message"),
                                text(j, "provider"),
                                nullableText(j, "provider_txn"),
                                text(j, "status"),
                                nullableText(j, "note"),
                                nullableText(j, "comment_id"),
                                ts(j.get("created_at"), Timestamp.from(Instant.now())),
                                ts(j.get("paid_at"), null))
                        .update();
                n++;
            }
        } catch (Exception e) {
            log.warn("[payment_db] Seed orders skipped: {}", e.getMessage());
        }
        return n;
    }

    private static String text(JsonNode j, String field) {
        JsonNode n = j.get(field);
        return n == null || n.isNull() ? "" : n.asText("");
    }

    private static String nullableText(JsonNode j, String field) {
        JsonNode n = j.get(field);
        return n == null || n.isNull() ? null : n.asText();
    }

    private static Timestamp ts(JsonNode n, Timestamp fallback) {
        if (n == null || n.isNull()) return fallback;
        String iso = n.isObject() && n.has("$date") ? n.get("$date").asText() : n.asText();
        if (iso == null || iso.isBlank()) return fallback;
        try {
            return Timestamp.from(Instant.parse(iso));
        } catch (Exception e) {
            return fallback;
        }
    }
}
