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
 * Initializes PostgreSQL relational + JSONB schema for `admin_db` (`admin_audit`)
 * and imports demo seed JSONL records when empty.
 */
@Component
public class AdminSchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(AdminSchemaInitializer.class);

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final AppPaths paths;
    private final boolean seedEnabled;
    private final SchemaMigrator schema;

    public AdminSchemaInitializer(JdbcClient jdbc, ObjectMapper mapper, AppPaths paths,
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
                CREATE TABLE IF NOT EXISTS admin_audit (
                    id VARCHAR(64) PRIMARY KEY,
                    admin_id VARCHAR(64),
                    admin_name VARCHAR(120),
                    action VARCHAR(80) NOT NULL,
                    target_type VARCHAR(40),
                    target_id VARCHAR(64),
                    target_label VARCHAR(255),
                    detail JSONB,
                    ip VARCHAR(128),
                    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                )
                """,
                "CREATE INDEX IF NOT EXISTS idx_admin_audit_created ON admin_audit (created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_admin_audit_target ON admin_audit (target_id, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_admin_audit_type_target ON admin_audit (target_type, target_id, created_at DESC)",
                "CREATE INDEX IF NOT EXISTS idx_admin_audit_action ON admin_audit (action)"
        );
        // DDL chay bang tai khoan owner; tai khoan app chi co SELECT/INSERT/UPDATE (+ DELETE tren bang cho phep)
        schema.migrate(ddl,
                /* deletable */ List.of(),
                /* appendOnly */ List.of("admin_audit"));
        log.info("[admin_db] PostgreSQL schema verified (admin_audit + JSONB)");
    }

    private void seedIfEmpty() {
        Long count = jdbc.sql("SELECT COUNT(*) FROM admin_audit").query(Long.class).single();
        if (count != null && count > 0) return;

        Path seedDir = resolveSeedDir();
        if (seedDir == null) return;
        Path file = seedDir.resolve("admin_audit.jsonl");
        if (!Files.isRegularFile(file)) return;

        int n = 0;
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) continue;
                JsonNode doc = mapper.readTree(line);
                String id = text(doc, "id");
                String action = text(doc, "action");
                if (id == null || action == null) continue;
                JsonNode detailNode = doc.get("detail");
                String detailJson = (detailNode == null || detailNode.isNull()) ? null : mapper.writeValueAsString(detailNode);
                jdbc.sql("""
                        INSERT INTO admin_audit (id, admin_id, admin_name, action, target_type, target_id, target_label, detail, ip, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """)
                        .params(
                                id,
                                text(doc, "admin_id"),
                                text(doc, "admin_name"),
                                action,
                                text(doc, "target_type"),
                                text(doc, "target_id"),
                                text(doc, "target_label"),
                                detailJson,
                                text(doc, "ip"),
                                tsOrNow(doc, "created_at"))
                        .update();
                n++;
            }
            if (n > 0) log.info("[admin_db] Seeded PostgreSQL from admin_audit.jsonl: {} rows", n);
        } catch (Exception e) {
            log.warn("[admin_db] Seed admin_audit.jsonl failed: {}", e.getMessage());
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

    private static String text(JsonNode doc, String key) {
        JsonNode n = doc.get(key);
        return n == null || n.isNull() ? null : n.asText();
    }

    private static Timestamp tsOrNow(JsonNode doc, String key) {
        JsonNode n = doc.get(key);
        if (n != null && !n.isNull()) {
            try {
                if (n.isObject() && n.has("$date")) {
                    JsonNode d = n.get("$date");
                    if (d.isNumber()) return new Timestamp(d.asLong());
                    if (d.isTextual()) return Timestamp.from(Instant.parse(d.asText()));
                }
                if (n.isNumber()) return new Timestamp(n.asLong());
                if (n.isTextual()) return Timestamp.from(Instant.parse(n.asText()));
            } catch (Exception ignored) {}
        }
        return Timestamp.from(Instant.now());
    }
}
