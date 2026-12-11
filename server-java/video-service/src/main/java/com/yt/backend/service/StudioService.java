package com.yt.backend.service;

import com.yt.backend.mapper.VideoDtoMapper;
import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.common.FileStorage;
import com.yt.backend.dto.studio.*;
import com.yt.backend.dto.video.TagDto;
import com.yt.backend.entity.Video;
import com.yt.backend.entity.VideoMessage;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.repository.CommentRepository;
import com.yt.backend.repository.VideoReactionRepository;
import com.yt.backend.repository.VideoRepository;
import com.yt.backend.websocket.UserEvent;
import com.yt.backend.websocket.UserRealtime;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

/**
 * Trang Studio: nguoi dang quan ly video cua chinh minh, ke ca video dang an / bi chan
 * (services/StudioServices.js).
 */
@Service
public class StudioService {

    private static final int MAX_DESCRIPTION = 5000;

    private final VideoRepository videos;
    private final VideoReactionRepository reactions;
    private final CommentRepository comments;
    private final TagService tagService;
    private final VideoMessageService videoMessages;
    private final FileStorage fileStorage;
    private final InternalEventClient events;
    private final MembershipService memberships;
    private final MongoTemplate mongo;
    private final UserRealtime userRealtime;

    public StudioService(VideoRepository videos, VideoReactionRepository reactions, CommentRepository comments,
                         TagService tagService, VideoMessageService videoMessages, FileStorage fileStorage,
                         InternalEventClient events, MembershipService memberships, MongoTemplate mongo, UserRealtime userRealtime) {
        this.videos = videos;
        this.reactions = reactions;
        this.comments = comments;
        this.tagService = tagService;
        this.videoMessages = videoMessages;
        this.fileStorage = fileStorage;
        this.events = events;
        this.memberships = memberships;
        this.mongo = mongo;
        this.userRealtime = userRealtime;
    }

    /**
     * Trang thai hien thi cho nguoi dang, gop tu status + moderation + visibility:
     * - public:      dang hien
     * - unlisted:    nguoi dang an khoi danh sach, ai co link van xem duoc
     * - private:     nguoi dang de rieng tu, chi minh ho (va admin) xem duoc
     * - blocked:     bi admin chan, xem moderation de biet ly do
     * - resubmitted: da sua/thay video sau khi bi chan, cho admin duyet lai
     * - hidden:      admin an (khong qua man duyet)
     */
    private static String stateOf(Video v) {
        String state = v.moderationState();
        if ("blocked".equals(state)) return "blocked";
        if ("resubmitted".equals(state)) return "resubmitted";
        return v.isVisible() ? v.visibilityOrDefault() : "hidden";
    }

    private static boolean appealPending(Video v) {
        return v.getAppeal() != null && Boolean.TRUE.equals(v.getAppeal().getPending());
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }

    private static Query byId(String videoId) {
        return Query.query(Criteria.where("id").is(videoId));
    }

    /** Video cua chinh nguoi dang, khong phai thi 404 */
    private Video ownVideo(String userId, String videoId) {
        return videos.findOneByIdAndUserId(videoId, userId).orElseThrow(() -> ApiException.notFound("Không tìm thấy video"));
    }

    /** Danh sach video cua toi + so lieu tong */
    public StudioListResponse listVideos(String userId) {
        List<Video> rows = videos.findByUserId(userId, Sort.by(Sort.Direction.DESC, "uploadAt"));
        List<String> ids = rows.stream().map(Video::getId).toList();
        Map<String, Long> messageCounts = videoMessages.countByVideo(ids);

        List<StudioVideoItem> items = new ArrayList<>();
        long views = 0, likeSum = 0, commentSum = 0, blocked = 0;
        for (Video v : rows) {
            long view = v.getView() == null ? 0 : v.getView();
            long like = reactions.countByVideoIdAndAction(v.getId(), "like");
            long comment = comments.countByVideoId(v.getId());
            String state = stateOf(v);
            items.add(new StudioVideoItem(v.getId(), text(v.getTitle()), text(v.getSlug()), text(v.getThumbnail()),
                    v.getVideoGroup() == null ? Video.GROUP_MAIN : v.getVideoGroup(), v.getUploadAt(), v.getMediaUpdatedAt(),
                    state, PublicModeration.from(v.getModeration()), appealPending(v),
                    messageCounts.getOrDefault(v.getId(), 0L), v.isMembersOnly(), v.visibilityOrDefault(),
                    new StudioVideoItem.Stats(view, like, comment), v.getCompression()));
            views += view;
            likeSum += like;
            commentSum += comment;
            if ("blocked".equals(state)) blocked++;
        }
        return new StudioListResponse(items, new StudioListResponse.Summary(items.size(), views, likeSum, commentSum, blocked));
    }

    /** Chi tiet 1 video de sua + lich su trao doi voi admin */
    public StudioVideoDetail getVideo(String userId, String videoId) {
        Video v = ownVideo(userId, videoId);
        String id = v.getId();
        List<String> tags = tagService.getTagsByVideoIds(List.of(id)).getOrDefault(id, List.of())
                .stream().map(TagDto::name).toList();
        List<VideoMessageDto> messages = videoMessages.list(id).stream()
                .map(m -> VideoDtoMapper.toDto(m).forCreator()).toList();
        return new StudioVideoDetail(id, text(v.getTitle()), text(v.getSlug()), text(v.getDescription()), text(v.getSrc()),
                text(v.getThumbnail()), v.getVideoGroup() == null ? Video.GROUP_MAIN : v.getVideoGroup(), v.isMembersOnly(),
                v.visibilityOrDefault(), v.getUploadAt(), v.getMediaUpdatedAt(), stateOf(v), PublicModeration.from(v.getModeration()),
                appealPending(v), tags,
                new StudioVideoItem.Stats(v.getView() == null ? 0 : v.getView(),
                        reactions.countByVideoIdAndAction(id, "like"), comments.countByVideoId(id)),
                messages, v.getCompression());
    }

    /**
     * Sua tieu de / mo ta / tag / thumbnail / che do hoi vien / che do hien thi. Khong doi id nen luot xem, like, binh luan giu nguyen.
     * Field null nghia la khong gui len.
     */
    public StudioVideoResponse updateDetails(String userId, String videoId, UpdateVideoRequest req, MultipartFile thumbFile)
            throws IOException {
        Video v = ownVideo(userId, videoId);

        Update update = new Update();
        if (req.title() != null) {
            String title = req.title().trim();
            String slug = VideoService.slugOf(title);
            if (!slug.equals(v.getSlug()) && videos.existsBySlugAndIdNot(slug, v.getId())) {
                throw ApiException.badRequest("Tiêu đề video đã tồn tại");
            }
            update.set("title", title).set("slug", slug);
        }
        if (req.description() != null) {
            String d = req.description().trim();
            if (d.length() > MAX_DESCRIPTION) d = d.substring(0, MAX_DESCRIPTION);
            update.set("description", d.isEmpty() ? "No description" : d);
        }
        if (req.membersOnly() != null) {
            boolean on = "true".equals(req.membersOnly());
            if (on && v.isShort()) throw ApiException.badRequest("Short không thể đặt chỉ dành cho hội viên");
            if (on && !memberships.hasActiveTier(userId)) {
                throw ApiException.badRequest("Hãy tạo ít nhất 1 gói hội viên (Studio → Kiếm tiền) trước khi khoá video");
            }
            update.set("members_only", on);
        }
        // Khong dung toi status: video admin dang an / chan van an, doi visibility chi co tac dung khi duoc hien lai
        if (req.visibility() != null) update.set("visibility", req.visibility());
        // Da qua moi buoc kiem tra moi luu file (co the la day len Firebase)
        String newThumb = null;
        if (thumbFile != null && !thumbFile.isEmpty()) {
            newThumb = fileStorage.store(thumbFile, "thumb");
            update.set("thumbnail", newThumb);
        }

        if (!update.getUpdateObject().isEmpty()) mongo.updateFirst(byId(v.getId()), update, Video.class);
        // tags gui len dang chuoi JSON (FormData), TagService tu chuan hoa va bo trung
        if (req.tags() != null) tagService.setVideoTags(v.getId(), req.tags());
        if (newThumb != null && !newThumb.equals(v.getThumbnail())) fileStorage.removeStored(v.getThumbnail());

        return new StudioVideoResponse(true, getVideo(userId, v.getId()));
    }

    /**
     * Thay file video (va thumbnail neu co) nhung giu nguyen id -> luot xem, like, binh luan, thu vien van con.
     * Noi dung moi phai duoc duyet lai:
     * - video dang bi chan -> 'resubmitted', van an toi khi admin duyet
     * - video khac -> van hien, quay lai hang doi "Cho duyet"
     * Moc OP/ED (speciallist) theo file cu nen bi xoa; phu de giu lai, nguoi dang tu chinh neu lech.
     */
    public StudioVideoResponse replaceMedia(AuthUser user, String videoId, MultipartFile videoFile,
                                           MultipartFile thumbFile) throws IOException {
        Video v = ownVideo(user.id(), videoId);
        if (videoFile == null || videoFile.isEmpty()) throw ApiException.badRequest("Chưa chọn file video mới");
        boolean hasThumb = thumbFile != null && !thumbFile.isEmpty();

        Date now = new Date();
        String src = fileStorage.store(videoFile, "video");
        Update update = new Update().set("src", src).set("media_updated_at", now)
                .unset("speciallist").unset("hls_url").unset("hls_qualities");
        String thumb = null;
        if (hasThumb) {
            try {
                thumb = fileStorage.store(thumbFile, "thumb");
                update.set("thumbnail", thumb);
            } catch (IOException | RuntimeException e) {
                fileStorage.removeStored(src);
                throw e;
            }
        }

        String state = v.moderationState();
        boolean wasBlocked = "blocked".equals(state) || "resubmitted".equals(state);
        if (wasBlocked) {
            // Giu rule/ghi chu cu de admin biet lan truoc sai o dau
            update.set("moderation.state", "resubmitted").set("appeal", new Video.Appeal(true, now));
        } else {
            update.unset("moderation");
        }
        mongo.updateFirst(byId(v.getId()), update, Video.class);

        fileStorage.removeStored(v.getSrc());
        if (thumb != null && !thumb.equals(v.getThumbnail())) fileStorage.removeStored(v.getThumbnail());

        videoMessages.add(v.getId(), "system", user, wasBlocked
                ? "Người đăng đã thay file video mới và gửi yêu cầu duyệt lại."
                : "Người đăng đã thay file video mới.");
        return new StudioVideoResponse(true, getVideo(user.id(), v.getId()));
    }

    /**
     * Nguoi dang nhan cho admin. resubmit = true: video dang bi chan duoc danh dau "cho duyet lai"
     * (dung sau khi da sua tieu de/thumbnail ma khong can thay file).
     */
    public MessageItemResponse sendMessage(AuthUser user, String videoId, String content, boolean resubmit) {
        Video v = ownVideo(user.id(), videoId);
        VideoMessage item = videoMessages.add(v.getId(), "creator", user, content);

        Update update = Update.update("appeal", new Video.Appeal(true, new Date()));
        if (resubmit && "blocked".equals(v.moderationState())) update.set("moderation.state", "resubmitted");
        mongo.updateFirst(byId(v.getId()), update, Video.class);
        return new MessageItemResponse(true, VideoDtoMapper.toDto(item));
    }

    /**
     * Thong bao cho nguoi dang, bam vao se mo dung video trong Studio.
     * Neu ho dang mo Studio thi video do tu tai lai ngay (admin tra loi / chan / hien lai) qua /ws/user.
     */
    public void notifyCreator(String userId, String videoId, String title, String content) {
        String link = "/studio?video=" + FileStorage.encodeURIComponent(String.valueOf(videoId)) + "&tab=messages";
        events.sendNotification(userId, title, content, link);
        userRealtime.sendTo(userId, new UserEvent.StudioVideo(videoId, title, content));
    }

    public static String normalizePreset(String preset) {
        if (preset == null || preset.isBlank()) return "balanced";
        return switch (preset.trim().toLowerCase(Locale.ROOT)) {
            case "compact", "balanced", "high", "none" -> preset.trim().toLowerCase(Locale.ROOT);
            default -> "balanced";
        };
    }

    /** Danh dau video vao hang doi nen va day sang media-service */
    public Video.Compression enqueueCompression(String videoId, String src, String group, String preset, Long originalSize) {
        String mode = normalizePreset(preset);
        Video.Compression c = new Video.Compression();
        c.setPreset(mode);
        c.setOriginalSize(originalSize);
        c.setUpdatedAt(new Date());

        if ("none".equals(mode) || src == null || !src.startsWith("/video/")) {
            c.setStatus("none");
            mongo.updateFirst(byId(videoId), Update.update("compression", c), Video.class);
            return c;
        }
        c.setStatus("queued");
        mongo.updateFirst(byId(videoId), Update.update("compression", c), Video.class);
        events.enqueueVideoCompression(videoId, src, group, mode);
        return c;
    }

    /** Chu kenh tu bam "Nen video" trong Studio */
    public Video.Compression requestCompression(String userId, String videoId, String preset) {
        Video v = ownVideo(userId, videoId);
        if (v.getSrc() == null || !v.getSrc().startsWith("/video/")) {
            throw ApiException.badRequest("Chỉ hỗ trợ nén video đang lưu cục bộ trên máy chủ");
        }
        String mode = normalizePreset(preset);
        if ("none".equals(mode)) mode = "balanced";
        return enqueueCompression(v.getId(), v.getSrc(),
                v.getVideoGroup() == null ? Video.GROUP_MAIN : v.getVideoGroup(), mode, null);
    }

    /** Callback tu media-service sau khi cap nhat trang thai / nen xong + tao HLS ABR */
    public void applyCompressionResult(String videoId, String status, String preset, String newSrc,
                                       Long originalSize, Long compressedSize, Integer savedPercent,
                                       Integer width, Integer height, Double duration, String codec,
                                       String hlsUrl, List<String> hlsQualities, String error) {
        Video v = videos.findOneById(videoId).orElse(null);
        if (v == null) return;

        Video.Compression c = v.getCompression() != null ? v.getCompression() : new Video.Compression();
        c.setStatus(status);
        if (preset != null) c.setPreset(preset);
        if (originalSize != null) c.setOriginalSize(originalSize);
        if (compressedSize != null) c.setCompressedSize(compressedSize);
        if (savedPercent != null) c.setSavedPercent(savedPercent);
        if (width != null) c.setWidth(width);
        if (height != null) c.setHeight(height);
        if (duration != null) c.setDuration(duration);
        if (codec != null) c.setCodec(codec);
        if (hlsUrl != null && !hlsUrl.isBlank()) c.setHlsUrl(hlsUrl);
        if (hlsQualities != null && !hlsQualities.isEmpty()) c.setHlsQualities(hlsQualities);
        c.setError(error);
        c.setUpdatedAt(new Date());

        Update update = Update.update("compression", c);
        if ("done".equals(status) && newSrc != null && newSrc.startsWith("/video/")) {
            update.set("src", newSrc);
            update.set("media_updated_at", new Date());
        }
        if (hlsUrl != null && hlsUrl.startsWith("/hls/")) {
            update.set("hls_url", hlsUrl);
            update.set("hls_qualities", hlsQualities == null ? List.of() : hlsQualities);
        }
        mongo.updateFirst(byId(videoId), update, Video.class);

        if ("done".equals(status) || "skipped".equals(status) || "failed".equals(status)) {
            String hlsNote = (hlsQualities != null && !hlsQualities.isEmpty())
                    ? " · HLS ABR (" + String.join("/", hlsQualities) + ")"
                    : "";
            String msg = switch (status) {
                case "done" -> "Nén video hoàn tất (giảm " + (savedPercent == null ? 0 : savedPercent) + "%)" + hlsNote;
                case "skipped" -> "Video gốc đã tối ưu sẵn" + hlsNote;
                default -> "Nén video thất bại, vẫn giữ nguyên bản gốc";
            };
            userRealtime.sendTo(v.getUserId(), new UserEvent.StudioVideo(videoId, "Trạng thái nén & HLS", msg));
        }
    }
}
