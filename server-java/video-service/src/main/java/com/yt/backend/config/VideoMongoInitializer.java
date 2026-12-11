package com.yt.backend.config;

import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Ensures MongoDB indexes and seeds demo JSONL collections strictly owned by `video-service` (`video_db`).
 */
@Component
public class VideoMongoInitializer {

    private static final Logger log = LoggerFactory.getLogger(VideoMongoInitializer.class);
    private static final int BATCH = 1000;

    private static final List<String> VIDEO_COLLECTIONS = List.of(
            "videos", "tags", "video_tags", "action_video", "action_comment",
            "comments", "library", "value_in_library", "report_comment",
            "subtitles", "video_messages"
    );

    private final MongoTemplate mongo;
    private final AppPaths paths;
    private final boolean seedEnabled;
    private final String ownerUri;

    /**
     * @param ownerUri ket noi bang tai khoan owner (chi co quyen tao index / collection) de tao index.
     *                 Rong -> dung ket noi chinh (dev local khong bat auth).
     */
    public VideoMongoInitializer(MongoTemplate mongo, AppPaths paths,
                                 @Value("${app.seed.enabled:true}") boolean seedEnabled,
                                 @Value("${app.mongo.owner-uri:}") String ownerUri) {
        this.mongo = mongo;
        this.paths = paths;
        this.seedEnabled = seedEnabled;
        this.ownerUri = ownerUri;
    }

    private record Def(String collection, Index index) {}

    private static Index on(String... fields) {
        Index index = new Index();
        for (String f : fields) {
            boolean desc = f.startsWith("-");
            index.on(desc ? f.substring(1) : f, desc ? Sort.Direction.DESC : Sort.Direction.ASC);
        }
        return index;
    }

    private static Def idx(String col, String... fields) {
        return new Def(col, on(fields));
    }

    private static Def unique(String col, String... fields) {
        return new Def(col, on(fields).unique());
    }

    private static final List<Def> INDEXES = List.of(
            unique("videos", "id"),
            idx("videos", "slug"),
            idx("videos", "user_id"),
            idx("videos", "status", "video_group"),
            new Def("videos", on("appeal.pending").sparse()),
            unique("tags", "id"),
            unique("tags", "slug"),
            unique("video_tags", "video_id", "tag_id"),
            idx("video_tags", "tag_id"),
            unique("action_video", "id"),
            unique("action_video", "video_id", "user_id"),
            unique("action_comment", "id"),
            unique("action_comment", "comment_id", "user_id"),
            idx("action_comment", "user_id"),
            unique("comments", "id"),
            idx("comments", "video_id", "created_at"),
            idx("comments", "parent_id"),
            unique("library", "id"),
            idx("library", "user_id"),
            unique("value_in_library", "id"),
            unique("value_in_library", "library_id", "video_id"),
            unique("report_comment", "id"),
            idx("report_comment", "status", "-created_at"),
            idx("report_comment", "comment_id"),
            unique("subtitles", "video_id", "lang"),
            idx("video_messages", "video_id", "created_at")
    );

    @EventListener(ApplicationReadyEvent.class)
    @Order(-10)
    public void init() {
        if (seedEnabled) {
            seedIfEmpty();
        }
        ensureIndexes();
    }

    private void seedIfEmpty() {
        if (mongo.getCollection("videos").estimatedDocumentCount() > 0) {
            log.info("[video_db] Already seeded, skipping JSONL import");
            return;
        }
        Path dir = resolveSeedDir();
        if (dir == null) return;

        int total = 0;
        for (String col : VIDEO_COLLECTIONS) {
            Path file = dir.resolve(col + ".jsonl");
            if (!Files.isRegularFile(file)) continue;
            try {
                List<Document> batch = new ArrayList<>();
                int count = 0;
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (line.isBlank()) continue;
                    batch.add(Document.parse(line));
                    if (batch.size() == BATCH) {
                        mongo.getCollection(col).insertMany(batch);
                        count += batch.size();
                        batch.clear();
                    }
                }
                if (!batch.isEmpty()) {
                    mongo.getCollection(col).insertMany(batch);
                    count += batch.size();
                }
                total += count;
                log.info("[video_db] Seeded {}: {} docs", col, count);
            } catch (Exception e) {
                log.warn("[video_db] Failed seeding {}: {}", col, e.getMessage());
            }
        }
        if (total > 0) {
            log.info("[video_db] Seeded {} total documents into MongoDB database '{}'", total, mongo.getDb().getName());
        }
    }

    private void ensureIndexes() {
        if (ownerUri == null || ownerUri.isBlank()) {
            ensureIndexes(mongo);
            return;
        }
        // Tai khoan app khong co quyen createIndex: dung ket noi owner tam thoi roi dong lai
        ConnectionString cs = new ConnectionString(ownerUri);
        try (MongoClient client = MongoClients.create(cs)) {
            ensureIndexes(new MongoTemplate(client, cs.getDatabase() != null ? cs.getDatabase() : mongo.getDb().getName()));
        }
    }

    private void ensureIndexes(MongoTemplate target) {
        for (Def d : INDEXES) {
            try {
                target.indexOps(d.collection()).ensureIndex(d.index());
            } catch (RuntimeException err) {
                log.warn("[video_db] Index warning on {}: {}", d.collection(), err.getMessage());
            }
        }
        log.info("[video_db] MongoDB indexes verified on database '{}'", target.getDb().getName());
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
}
