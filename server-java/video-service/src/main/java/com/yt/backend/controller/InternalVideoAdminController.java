package com.yt.backend.controller;

import com.yt.backend.mapper.VideoDtoMapper;
import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.common.FileStorage;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.common.VideoRules;
import com.yt.backend.dto.PageResponse;
import com.yt.backend.dto.Paging;
import com.yt.backend.dto.admin.*;
import com.yt.backend.dto.studio.VideoMessageDto;
import com.yt.backend.entity.*;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.internal.InternalSecurity;
import com.yt.backend.repository.*;
import com.yt.backend.service.VideoMessageService;
import com.yt.backend.websocket.UserEvent;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.DateOperators;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Internal Admin API on video-service backed strictly by isolated MongoDB `video_db`.
 * Keeps `admin-service` (PostgreSQL `admin_db`) completely decoupled from `video_db`.
 */
@RestController
@RequestMapping("/internal/admin/video")
public class InternalVideoAdminController {

    private static final String TZ = "Asia/Ho_Chi_Minh";

    private final MongoTemplate mongo;
    private final VideoRepository videos;
    private final CommentRepository comments;
    private final CommentReactionRepository commentReactions;
    private final CommentReportRepository commentReports;
    private final VideoReactionRepository videoReactions;
    private final VideoTagRepository videoTags;
    private final TagRepository tags;
    private final LibraryRepository libraries;
    private final LibraryItemRepository libraryItems;
    private final SubtitleRepository subtitles;
    private final VideoMessageRepository messages;
    private final VideoMessageService videoMessages;
    private final InternalEventClient events;
    private final FileStorage storage;
    private final InternalSecurity security;

    public InternalVideoAdminController(MongoTemplate mongo, VideoRepository videos, CommentRepository comments,
                                        CommentReactionRepository commentReactions, CommentReportRepository commentReports,
                                        VideoReactionRepository videoReactions, VideoTagRepository videoTags,
                                        TagRepository tags, LibraryRepository libraries, LibraryItemRepository libraryItems,
                                        SubtitleRepository subtitles, VideoMessageRepository messages,
                                        VideoMessageService videoMessages, InternalEventClient events,
                                        FileStorage storage, InternalSecurity security) {
        this.mongo = mongo;
        this.videos = videos;
        this.comments = comments;
        this.commentReactions = commentReactions;
        this.commentReports = commentReports;
        this.videoReactions = videoReactions;
        this.videoTags = videoTags;
        this.tags = tags;
        this.libraries = libraries;
        this.libraryItems = libraryItems;
        this.subtitles = subtitles;
        this.messages = messages;
        this.videoMessages = videoMessages;
        this.events = events;
        this.storage = storage;
        this.security = security;
    }

    public record IdsBody(List<String> ids) {}
    public record StatusBody(int status) {}
    public record BulkStatusBody(List<String> ids, int status) {}
    public record ModerateCmd(String decision, List<String> rules, String note, Double atTime, String adminId, String adminUsername) {}
    public record ReplyCmd(String content, String adminId, String adminUsername) {}
    public record RemovedComment(String id, String videoId) {}
    public record PurgedResult(long deleted, List<RemovedComment> removed) {}
    public record DeletedContentResult(long videos, PurgedResult comments) {}

    private record CountRow(String id, long n) {}
    private record SumRow(String id, long total) {}
    private record DayCount(String id, long n) {}
    private record CreatorRow(String id, long views, long videos) {}

    private Map<String, Long> countBy(Class<?> entity, String field, Collection<String> values, Criteria extra) {
        if (values == null || values.isEmpty()) return Map.of();
        Criteria match = Criteria.where(field).in(values);
        if (extra != null) match = new Criteria().andOperator(match, extra);
        Aggregation agg = Aggregation.newAggregation(Aggregation.match(match), Aggregation.group(field).count().as("n"));
        return mongo.aggregate(agg, entity, CountRow.class).getMappedResults().stream()
                .filter(r -> r.id() != null)
                .collect(Collectors.toMap(CountRow::id, CountRow::n));
    }

    private long sumViews(Criteria match) {
        Aggregation agg = Aggregation.newAggregation(Aggregation.match(match), Aggregation.group().sum("view").as("total"));
        SumRow row = mongo.aggregate(agg, Video.class, SumRow.class).getUniqueMappedResult();
        return row == null ? 0 : row.total();
    }

    private static Query byId(String id) {
        return Query.query(Criteria.where("id").is(id));
    }

    private static String textOr(String s, String fallback) {
        return s == null || s.isEmpty() ? fallback : s;
    }

    private static String uname(Map<String, InternalEventClient.UserSummary> map, String id) {
        InternalEventClient.UserSummary u = id == null ? null : map.get(id);
        return u == null ? null : u.username();
    }

    private void notifyCreator(String userId, String videoId, String title, String content) {
        String link = "/studio?video=" + FileStorage.encodeURIComponent(String.valueOf(videoId)) + "&tab=messages";
        events.sendNotification(userId, title, content, link);
        events.sendUserEvent(userId, new UserEvent.StudioVideo(videoId, title, content));
    }

    private void clearBlocked(Criteria filter) {
        mongo.updateMulti(Query.query(new Criteria().andOperator(filter,
                        Criteria.where("moderation.state").in("blocked", "resubmitted"))),
                new Update().unset("moderation").unset("appeal"), Video.class);
    }

    private long deleteCommentTrees(List<String> rootIds) {
        if (rootIds == null || rootIds.isEmpty()) return 0;
        Set<String> ids = new LinkedHashSet<>(rootIds);
        List<String> frontier = new ArrayList<>(ids);
        while (!frontier.isEmpty()) {
            frontier = comments.findByParentIdIn(frontier).stream().map(Comment::getId).filter(id -> !ids.contains(id)).toList();
            ids.addAll(frontier);
        }
        long deleted = comments.deleteByIdIn(ids);
        commentReactions.deleteByCommentIdIn(ids);
        mongo.updateMulti(Query.query(Criteria.where("comment_id").in(ids)), Update.update("status", 1), CommentReport.class);
        return deleted;
    }

    private long deleteVideosByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) return 0;
        List<Video> list = videos.findByIdIn(ids);
        deleteCommentTrees(comments.findByVideoIdIn(ids).stream().map(Comment::getId).toList());
        videoReactions.deleteByVideoIdIn(ids);
        videoTags.deleteByVideoIdIn(ids);
        subtitles.deleteByVideoIdIn(ids);
        messages.deleteByVideoIdIn(ids);
        libraryItems.deleteByVideoIdIn(ids);
        commentReports.deleteByVideoIdIn(ids);
        videos.deleteAll(list);
        list.forEach(v -> {
            storage.removeStored(v.getSrc());
            storage.removeStored(v.getThumbnail());
        });
        return list.size();
    }

    // ==================== STATS & COUNTS ====================

    @GetMapping("/stats")
    public Map<String, Object> stats(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret) {
        security.verify(secret);
        List<Video> recent = mongo.find(new Query().with(Sort.by(Sort.Direction.DESC, "uploadAt")).limit(5), Video.class);
        Map<String, InternalEventClient.UserSummary> names = events.fetchUsersByIds(
                recent.stream().map(Video::getUserId).filter(Objects::nonNull).toList());

        List<StatsResponse.RecentVideo> recentDtos = recent.stream()
                .map(v -> new StatsResponse.RecentVideo(v.getId(), v.getTitle(), v.getSlug(), v.getView(),
                        v.getStatus(), v.getUploadAt(), uname(names, v.getUserId())))
                .toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalVideos", videos.count());
        out.put("visibleVideos", videos.countByStatus(Video.VISIBLE));
        out.put("totalViews", sumViews(new Criteria()));
        out.put("totalComments", comments.count());
        out.put("totalCommentReports", commentReports.count());
        out.put("pendingCommentReports", commentReports.countByStatus(0));
        out.put("appealsPending", videos.countAppealsPending());
        out.put("totalTags", tags.count());
        out.put("recentVideos", recentDtos);
        return out;
    }

    @PostMapping("/counts/by-user")
    public Map<String, Long> videoCountsByUser(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody IdsBody body) {
        security.verify(secret);
        return countBy(Video.class, "user_id", body == null ? List.of() : body.ids(), null);
    }

    @GetMapping("/users/{userId}/summary")
    public Map<String, Object> userVideoSummary(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String userId) {
        security.verify(secret);
        List<String> commentIds = comments.findByUserId(userId).stream().map(Comment::getId).toList();
        List<Comment> recent = comments.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 8));
        Map<String, Video> titles = videos.findByIdIn(recent.stream().map(Comment::getVideoId)
                        .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Video::getId, Function.identity(), (a, b) -> a));

        List<UserDetailResponse.RecentComment> recentComments = recent.stream().map(c -> {
            Video v = titles.get(c.getVideoId());
            return new UserDetailResponse.RecentComment(c.getId(), c.getContent(), c.getCreatedAt(), c.getVideoId(),
                    v == null ? null : v.getTitle());
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("videos", videos.countByUserId(userId));
        out.put("visibleVideos", videos.countByUserIdAndStatus(userId, Video.VISIBLE));
        out.put("views", sumViews(Criteria.where("user_id").is(userId)));
        out.put("comments", (long) commentIds.size());
        out.put("commentReports", commentIds.isEmpty() ? 0L : commentReports.countByCommentIdIn(commentIds));
        out.put("recentComments", recentComments);
        return out;
    }

    // ==================== USER CONTENT MODERATION / CLEANUP ====================

    @DeleteMapping("/users/{userId}/comments")
    public PurgedResult purgeUserComments(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String userId) {
        security.verify(secret);
        List<Comment> roots = comments.findByUserId(userId);
        long deleted = roots.isEmpty() ? 0 : deleteCommentTrees(roots.stream().map(Comment::getId).toList());
        List<RemovedComment> removed = roots.stream().map(c -> new RemovedComment(c.getId(), c.getVideoId())).toList();
        return new PurgedResult(deleted, removed);
    }

    @PatchMapping("/users/{userId}/videos/status")
    public ModifiedResponse setUserVideosStatus(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String userId,
            @RequestBody StatusBody body) {
        security.verify(secret);
        long modified = mongo.updateMulti(Query.query(Criteria.where("user_id").is(userId)),
                Update.update("status", body.status()), Video.class).getModifiedCount();
        if (body.status() == 1) clearBlocked(Criteria.where("user_id").is(userId));
        return new ModifiedResponse(true, modified);
    }

    @DeleteMapping("/users/{userId}/content")
    public DeletedContentResult deleteUserContent(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String userId) {
        security.verify(secret);
        long videoCount = deleteVideosByIds(videos.findByUserId(userId, Sort.unsorted()).stream().map(Video::getId).toList());
        List<Comment> roots = comments.findByUserId(userId);
        long deletedComments = roots.isEmpty() ? 0 : deleteCommentTrees(roots.stream().map(Comment::getId).toList());
        List<RemovedComment> removed = roots.stream().map(c -> new RemovedComment(c.getId(), c.getVideoId())).toList();

        List<String> libraryIds = libraries.findByUserId(userId).stream().map(Library::getId).toList();
        videoReactions.deleteByUserId(userId);
        commentReactions.deleteByUserId(userId);
        if (!libraryIds.isEmpty()) libraryItems.deleteByLibraryIdIn(libraryIds);
        libraries.deleteByUserId(userId);
        commentReports.deleteByUserId(userId);
        return new DeletedContentResult(videoCount, new PurgedResult(deletedComments, removed));
    }

    // ==================== VIDEOS ====================

    @GetMapping("/videos")
    public PageResponse<AdminVideoRow> listVideos(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String moderation,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        security.verify(secret);
        Paging p = Paging.of(String.valueOf(page), String.valueOf(size));
        List<Criteria> conditions = new ArrayList<>();
        if (search != null && !search.isEmpty()) {
            List<String> userIds = events.searchUserIds(search);
            conditions.add(new Criteria().orOperator(MongoUtils.contains("title", search),
                    Criteria.where("user_id").in(userIds), Criteria.where("id").is(search)));
        }
        if ("0".equals(status) || "1".equals(status)) conditions.add(Criteria.where("status").is(Integer.parseInt(status)));
        if ("pending".equals(moderation)) {
            conditions.add(Criteria.where("moderation.state").nin("approved", "blocked"));
        } else if (moderation != null && Set.of("approved", "blocked", "resubmitted").contains(moderation)) {
            conditions.add(Criteria.where("moderation.state").is(moderation));
        } else if ("appeal".equals(moderation)) {
            conditions.add(Criteria.where("appeal.pending").is(true));
        }
        Query query = conditions.isEmpty() ? new Query() : Query.query(new Criteria().andOperator(conditions));

        long total = mongo.count(query, Video.class);
        List<Video> rows = mongo.find(query.with(p.pageable(Sort.by(Sort.Direction.DESC, "uploadAt"))), Video.class);
        Map<String, InternalEventClient.UserSummary> names = events.fetchUsersByIds(
                rows.stream().map(Video::getUserId).filter(Objects::nonNull).toList());
        Map<String, Long> commentCounts = countBy(Comment.class, "video_id", rows.stream().map(Video::getId).toList(), null);

        List<AdminVideoRow> items = rows.stream().map(v -> new AdminVideoRow(v.getId(), v.getTitle(), v.getSlug(),
                v.getThumbnail(), v.getView(), v.getStatus(), v.getUploadAt(), v.getVideoGroup(), v.getUserId(),
                v.getModeration() == null ? null : new AdminVideoRow.Moderation(v.getModeration().getState(), v.getModeration().getRules()),
                v.getAppeal() == null ? null : new AdminVideoRow.Appeal(v.getAppeal().getPending()),
                uname(names, v.getUserId()), commentCounts.getOrDefault(v.getId(), 0L))).toList();
        return PageResponse.of(items, total, p);
    }

    @GetMapping("/videos/{id}")
    public Map<String, Object> videoForReview(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id) {
        security.verify(secret);
        Video v = videos.findOneById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy video"));
        String userId = v.getUserId();

        List<String> tagIds = videoTags.findByVideoId(id).stream().map(VideoTag::getTagId).distinct().toList();
        Map<String, Tag> tagMap = tags.findByIdIn(tagIds).stream().collect(Collectors.toMap(Tag::getId, Function.identity(), (a, b) -> a));
        List<String> tagNames = tagIds.stream().map(tagMap::get).filter(Objects::nonNull).map(Tag::getName).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("userId", userId);
        out.put("title", textOr(v.getTitle(), ""));
        out.put("slug", textOr(v.getSlug(), ""));
        out.put("description", textOr(v.getDescription(), ""));
        out.put("src", textOr(v.getSrc(), ""));
        out.put("thumbnail", textOr(v.getThumbnail(), ""));
        out.put("videoGroup", textOr(v.getVideoGroup(), Video.GROUP_MAIN));
        out.put("speciallist", v.getSpeciallist());
        out.put("status", v.getStatus());
        out.put("uploadAt", v.getUploadAt());
        out.put("moderation", VideoDtoMapper.toDto(v.getModeration()));
        out.put("appeal", VideoDtoMapper.toDto(v.getAppeal()));
        out.put("mediaUpdatedAt", v.getMediaUpdatedAt());
        out.put("messages", videoMessages.list(id).stream().map(VideoDtoMapper::toDto).toList());
        out.put("tags", tagNames);
        out.put("stats", new VideoReviewResponse.Stats(
                v.getView() == null ? 0 : v.getView(),
                videoReactions.countByVideoIdAndAction(id, "like"),
                videoReactions.countByVideoIdAndAction(id, "dislike"),
                comments.countByVideoId(id)));
        out.put("uploaderVideoCount", userId == null ? 0L : videos.countByUserId(userId));
        out.put("uploaderBlockedCount", userId == null ? 0L : videos.countByUserIdAndModerationState(userId, "blocked"));
        return out;
    }

    @PostMapping("/videos/{id}/moderate")
    public ModerateResponse moderateVideo(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody ModerateCmd cmd) {
        security.verify(secret);
        boolean block = "block".equals(cmd.decision());
        Video video = videos.findOneById(id).orElseThrow(() -> ApiException.badRequest("Không tìm thấy video"));

        List<String> picked = cmd.rules() == null ? List.of()
                : cmd.rules().stream().filter(VideoRules::isRule).distinct().toList();
        String note = cmd.note() == null ? "" : cmd.note().trim();
        if (block && picked.isEmpty()) throw ApiException.badRequest("Chọn ít nhất 1 tiêu chuẩn bị vi phạm");
        if (block && picked.contains("other") && note.isEmpty()) throw ApiException.badRequest("Chọn \"Khác\" thì cần ghi chú lý do");
        Double t = cmd.atTime();

        Video.Moderation moderation = new Video.Moderation();
        moderation.setState(block ? "blocked" : "approved");
        moderation.setRules(block ? picked : List.of());
        moderation.setNote(note);
        moderation.setAtTime(block && t != null && Double.isFinite(t) && t >= 0 ? (long) Math.floor(t) : null);
        moderation.setBy(cmd.adminId());
        moderation.setByName(cmd.adminUsername());
        moderation.setAt(new Date());

        mongo.updateFirst(byId(video.getId()),
                new Update().set("status", block ? 0 : 1).set("moderation", moderation).unset("appeal"), Video.class);

        String labels = String.join(", ", picked.stream().map(VideoRules::ruleLabel).toList());
        String prevState = video.moderationState();
        boolean wasBlocked = "blocked".equals(prevState) || "resubmitted".equals(prevState);
        String title = video.getTitle();
        String noteSuffix = note.isEmpty() ? "" : " Ghi chú: " + note;
        if (block) {
            notifyCreator(video.getUserId(), video.getId(), "Video của bạn đã bị chặn",
                    "Video \"" + title + "\" vi phạm tiêu chuẩn cộng đồng: " + labels + "." + noteSuffix
                            + " Bấm để xem chi tiết, sửa video hoặc phản hồi admin.");
        } else if (wasBlocked) {
            notifyCreator(video.getUserId(), video.getId(), "Video của bạn đã được hiện lại",
                    "Video \"" + title + "\" đã được duyệt lại và hiển thị công khai." + noteSuffix);
        }
        AuthUser adminUser = new AuthUser(cmd.adminId(), "", cmd.adminUsername(), "admin");
        if (block || wasBlocked) {
            videoMessages.add(video.getId(), "system", adminUser, block
                    ? "Video bị chặn: " + labels + "." + noteSuffix
                    : "Video đã được duyệt và hiện lại." + noteSuffix);
        }
        return new ModerateResponse(true, title, VideoDtoMapper.toDto(moderation));
    }

    @PostMapping("/videos/{id}/messages")
    public ReplyResponse replyMessage(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody ReplyCmd cmd) {
        security.verify(secret);
        Video video = videos.findOneById(id).orElseThrow(() -> ApiException.badRequest("Không tìm thấy video"));
        AuthUser adminUser = new AuthUser(cmd.adminId(), "", cmd.adminUsername(), "admin");
        VideoMessage item = videoMessages.add(video.getId(), "admin", adminUser, cmd.content());
        mongo.updateFirst(byId(video.getId()), new Update().unset("appeal"), Video.class);

        String text = item.getContent();
        String preview = text.length() > 160 ? text.substring(0, 160) + "…" : text;
        notifyCreator(video.getUserId(), video.getId(), "Admin đã phản hồi về video của bạn",
                "\"" + video.getTitle() + "\": " + preview);
        return new ReplyResponse(true, video.getTitle(), VideoDtoMapper.toDto(item));
    }

    @PatchMapping("/videos/status")
    public ModifiedResponse setVideosStatus(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody BulkStatusBody body) {
        security.verify(secret);
        long modified = mongo.updateMulti(Query.query(Criteria.where("id").in(body.ids())),
                Update.update("status", body.status()), Video.class).getModifiedCount();
        if (body.status() == 1) clearBlocked(Criteria.where("id").in(body.ids()));
        return new ModifiedResponse(true, modified);
    }

    @PatchMapping("/videos/{id}/status")
    public Map<String, Object> setVideoStatus(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody StatusBody body) {
        security.verify(secret);
        if (mongo.updateFirst(byId(id), Update.update("status", body.status()), Video.class).getMatchedCount() == 0) {
            throw ApiException.badRequest("Không tìm thấy video");
        }
        if (body.status() == 1) clearBlocked(Criteria.where("id").is(id));
        return Map.of("ok", true);
    }

    // ==================== COMMENT REPORTS & COMMENTS ====================

    @GetMapping("/reports/comments")
    public PageResponse<CommentReportRow> listCommentReports(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        security.verify(secret);
        Paging p = Paging.of(String.valueOf(page), String.valueOf(size));
        Query query = "0".equals(status) || "1".equals(status)
                ? Query.query(Criteria.where("status").is(Integer.parseInt(status)))
                : new Query();
        long total = mongo.count(query, CommentReport.class);
        List<CommentReport> rows = mongo.find(query.with(p.pageable(Sort.by(Sort.Direction.DESC, "createdAt"))), CommentReport.class);

        Map<String, Comment> commentMap = comments.findByIdIn(rows.stream().map(CommentReport::getCommentId)
                        .filter(Objects::nonNull).toList()).stream()
                .collect(Collectors.toMap(Comment::getId, Function.identity(), (a, b) -> a));
        List<String> userIds = new ArrayList<>(rows.stream().map(CommentReport::getUserId).filter(Objects::nonNull).toList());
        commentMap.values().forEach(c -> { if (c.getUserId() != null) userIds.add(c.getUserId()); });
        Map<String, InternalEventClient.UserSummary> names = events.fetchUsersByIds(userIds);
        Map<String, Video> videoMap = videos.findByIdIn(rows.stream().map(CommentReport::getVideoId)
                        .filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Video::getId, Function.identity(), (a, b) -> a));

        List<CommentReportRow> items = rows.stream().map(r -> {
            Comment c = r.getCommentId() == null ? null : commentMap.get(r.getCommentId());
            Video v = r.getVideoId() == null ? null : videoMap.get(r.getVideoId());
            return new CommentReportRow(r.getId(), r.getReason(), r.getDetail(), r.getCreatedAt(), r.getStatus(),
                    r.getCommentId(), r.getVideoId(), c == null ? null : c.getContent(),
                    c == null ? null : uname(names, c.getUserId()), uname(names, r.getUserId()),
                    v == null ? null : v.getTitle());
        }).toList();
        return PageResponse.of(items, total, p);
    }

    @PatchMapping("/reports/comments/{id}/status")
    public Map<String, Object> setCommentReportStatus(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id,
            @RequestBody StatusBody body) {
        security.verify(secret);
        if (mongo.updateFirst(byId(id), Update.update("status", body.status()), CommentReport.class).getMatchedCount() == 0) {
            throw ApiException.badRequest("Không tìm thấy báo cáo");
        }
        return Map.of("ok", true);
    }

    @DeleteMapping("/comments/{id}")
    public Map<String, Object> deleteComment(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String id) {
        security.verify(secret);
        Comment comment = comments.findOneById(id).orElseThrow(() -> ApiException.badRequest("Không tìm thấy bình luận"));
        deleteCommentTrees(List.of(comment.getId()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("videoId", comment.getVideoId());
        return out;
    }

    // ==================== ANALYTICS ====================

    @GetMapping("/analytics")
    public Map<String, Object> analytics(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam(defaultValue = "30") int days) {
        security.verify(secret);
        int safeDays = Set.of(7, 30, 90).contains(days) ? days : 30;
        List<String> labels = lastDays(safeDays);
        Date since = Date.from(LocalDate.parse(labels.get(0)).atStartOfDay(ZoneId.of("+07:00")).toInstant());

        List<Long> videoSeries = perDay(Video.class, "uploadAt", labels, since);
        List<Long> commentSeries = perDay(Comment.class, "created_at", labels, since);
        List<Long> commentReportSeries = perDay(CommentReport.class, "created_at", labels, since);

        List<Video> topVideos = mongo.find(new Query().with(Sort.by(Sort.Direction.DESC, "view")).limit(8), Video.class);
        List<CreatorRow> topCreators = mongo.aggregate(Aggregation.newAggregation(
                Aggregation.group("user_id").sum("view").as("views").count().as("videos"),
                Aggregation.sort(Sort.Direction.DESC, "views"),
                Aggregation.limit(8)), Video.class, CreatorRow.class).getMappedResults();
        List<CountRow> topTags = mongo.aggregate(Aggregation.newAggregation(
                Aggregation.group("tag_id").count().as("n"),
                Aggregation.sort(Sort.by(Sort.Order.desc("n"), Sort.Order.asc("_id"))),
                Aggregation.limit(10)), VideoTag.class, CountRow.class).getMappedResults();
        Map<String, Long> reactions = mongo.aggregate(Aggregation.newAggregation(Aggregation.group("action").count().as("n")),
                        VideoReaction.class, CountRow.class).getMappedResults().stream()
                .filter(r -> r.id() != null).collect(Collectors.toMap(CountRow::id, CountRow::n));

        List<String> videoIds = topVideos.stream().map(Video::getId).toList();
        List<String> nameIds = new ArrayList<>(topVideos.stream().map(Video::getUserId).filter(Objects::nonNull).toList());
        topCreators.forEach(c -> { if (c.id() != null) nameIds.add(c.id()); });
        Map<String, InternalEventClient.UserSummary> names = events.fetchUsersByIds(nameIds);
        Map<String, Long> likes = countBy(VideoReaction.class, "video_id", videoIds, Criteria.where("action").is("like"));
        Map<String, Long> commentCounts = countBy(Comment.class, "video_id", videoIds, null);
        Map<String, Tag> tagMap = tags.findByIdIn(topTags.stream().map(CountRow::id).filter(Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(Tag::getId, Function.identity(), (a, b) -> a));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("videoSeries", videoSeries);
        out.put("commentSeries", commentSeries);
        out.put("commentReportSeries", commentReportSeries);
        out.put("likes", reactions.getOrDefault("like", 0L));
        out.put("dislikes", reactions.getOrDefault("dislike", 0L));
        out.put("topVideos", topVideos.stream().map(v -> new AnalyticsResponse.TopVideo(
                v.getId(), v.getTitle(), v.getView(), v.getStatus(),
                uname(names, v.getUserId()), likes.getOrDefault(v.getId(), 0L),
                commentCounts.getOrDefault(v.getId(), 0L))).toList());
        out.put("topCreators", topCreators.stream().map(c -> Map.of(
                "userId", c.id() == null ? "" : c.id(),
                "username", uname(names, c.id()) == null ? "" : uname(names, c.id()),
                "views", c.views(),
                "videos", c.videos())).toList());
        out.put("topTags", topTags.stream().map(t -> {
            Tag tag = t.id() == null ? null : tagMap.get(t.id());
            return new AnalyticsResponse.TopTag(t.id(), tag == null ? "(đã xoá)" : tag.getName(), t.n());
        }).toList());
        return out;
    }

    private List<Long> perDay(Class<?> entity, String field, List<String> labels, Date since) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where(field).gte(since)),
                Aggregation.project().and(DateOperators.dateOf(field).withTimezone(DateOperators.Timezone.valueOf(TZ))
                        .toString("%Y-%m-%d")).as("day"),
                Aggregation.group("day").count().as("n"));
        Map<String, Long> map = mongo.aggregate(agg, entity, DayCount.class).getMappedResults().stream()
                .collect(Collectors.toMap(DayCount::id, DayCount::n));
        return labels.stream().map(d -> map.getOrDefault(d, 0L)).toList();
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
