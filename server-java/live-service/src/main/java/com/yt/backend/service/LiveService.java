package com.yt.backend.service;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.common.FileStorage;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.live.*;
import com.yt.backend.entity.LiveChatMessage;
import com.yt.backend.entity.LiveStream;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.repository.LiveChatMessageRepository;
import com.yt.backend.repository.LiveStreamRepository;
import com.yt.backend.websocket.AdminEvent;
import com.yt.backend.websocket.LiveRoomManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

/** Core business logic for live streaming sessions, live chat, Super Chat, and reactions. */
@Service
public class LiveService {

    public static final List<String> CATEGORIES = List.of(
            "Gaming", "Âm nhạc", "Trò chuyện", "Công nghệ", "Học tập", "Giải trí", "Thể thao"
    );

    private final LiveStreamRepository streams;
    private final LiveChatMessageRepository chats;
    private final LiveRoomManager roomManager;
    private final InternalEventClient events;
    private final FileStorage fileStorage;
    private final MongoTemplate mongo;

    public LiveService(LiveStreamRepository streams, LiveChatMessageRepository chats,
                       LiveRoomManager roomManager, InternalEventClient events, FileStorage fileStorage,
                       MongoTemplate mongo) {
        this.streams = streams;
        this.chats = chats;
        this.roomManager = roomManager;
        this.events = events;
        this.fileStorage = fileStorage;
        this.mongo = mongo;
    }

    /** Pick Super Chat highlight color tier based on VND amount */
    public static String superChatColor(long amount) {
        if (amount >= 500_000) return "#e11d48"; // Rose/Crimson
        if (amount >= 200_000) return "#ea580c"; // Orange
        if (amount >= 100_000) return "#d97706"; // Amber/Gold
        if (amount >= 50_000)  return "#10b981"; // Emerald
        return "#2563eb";                         // Blue
    }

    public LiveListResponse list(String category, String query) {
        String cat = category == null ? "" : category.trim();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        List<LiveStream> all = streams.findAllByOrderByCreatedAtDesc();
        List<LiveStreamDto> liveList = new ArrayList<>();
        List<LiveStreamDto> recentList = new ArrayList<>();

        for (LiveStream s : all) {
            if (!cat.isEmpty() && !"all".equalsIgnoreCase(cat) && !"Tất cả".equalsIgnoreCase(cat)) {
                if (s.getCategory() == null || !s.getCategory().equalsIgnoreCase(cat)) continue;
            }
            if (!q.isEmpty()) {
                boolean matchTitle = s.getTitle() != null && s.getTitle().toLowerCase(Locale.ROOT).contains(q);
                boolean matchHost = s.getHostName() != null && s.getHostName().toLowerCase(Locale.ROOT).contains(q);
                boolean matchTag = s.getTags() != null && s.getTags().stream()
                        .anyMatch(t -> t != null && t.toLowerCase(Locale.ROOT).contains(q));
                if (!matchTitle && !matchHost && !matchTag) continue;
            }
            LiveStreamDto dto = toDto(s);
            if ("LIVE".equals(s.getStatus())) {
                liveList.add(dto);
            } else if (recentList.size() < 12) {
                recentList.add(dto);
            }
        }

        liveList.sort(Comparator.comparingLong(LiveStreamDto::viewerCount).reversed());
        long totalViewers = liveList.stream().mapToLong(LiveStreamDto::viewerCount).sum();
        return new LiveListResponse(liveList, recentList, liveList.size(), totalViewers);
    }

    public LiveDetailResponse detail(String streamId, AuthUser me) {
        LiveStream s = streams.findOneById(streamId)
                .orElseThrow(() -> ApiException.notFound("Phiên phát trực tiếp không tồn tại"));

        List<LiveChatMessage> raw = new ArrayList<>(
                chats.findByStreamIdOrderByCreatedAtDesc(streamId, PageRequest.of(0, 80)));
        Collections.reverse(raw);
        List<LiveChatDto> messages = raw.stream().map(LiveChatDto::from).toList();
        LiveChatDto pinned = messages.stream().filter(LiveChatDto::pinned).reduce((first, second) -> second).orElse(null);

        boolean isHost = me != null && (me.id().equals(s.getHostId()) || "admin".equals(me.role()));
        return new LiveDetailResponse(toDto(s), messages, pinned, isHost, isHost ? s.getStreamKey() : null);
    }

    public LiveDetailResponse create(AuthUser me, CreateLiveRequest req) {
        InternalEventClient.UserSummary host = events.fetchUserById(me.id());
        String hostId = host != null ? host.id() : me.id();
        String hostName = host != null && !host.username().isBlank() ? host.username() : me.username();
        String hostAvatar = host != null && !host.avatar().isBlank() ? host.avatar() : "/default-avatar.png";
        String mode = normalizeMode(req.streamMode(), req.streamUrl());

        LiveStream s = new LiveStream();
        s.setId(MongoUtils.uuid());
        s.setHostId(hostId);
        s.setHostName(hostName);
        s.setHostAvatar(hostAvatar);
        s.setTitle(req.title().trim());
        s.setDescription(req.description() == null ? "" : req.description().trim());
        s.setCategory(req.category() == null || req.category().isBlank() ? "Trò chuyện" : req.category().trim());
        s.setTags(cleanTags(req.tags()));
        s.setThumbnail(req.thumbnail() == null || req.thumbnail().isBlank() ? "/banner14banner14.jpg" : req.thumbnail().trim());
        s.setStatus("LIVE");
        s.setStreamMode(mode);
        s.setStreamUrl(req.streamUrl() == null || req.streamUrl().isBlank()
                ? ("DEMO".equals(mode) ? "/video/VideoTrailer.mp4" : "")
                : req.streamUrl().trim());
        s.setStreamKey("live_" + MongoUtils.uuid().replace("-", "").substring(0, 16));
        s.setViewerCount(1);
        s.setPeakViewers(1);
        s.setLikeCount(0);
        s.setChatEnabled(req.chatEnabled() == null || req.chatEnabled());
        Date now = new Date();
        s.setStartedAt(now);
        s.setCreatedAt(now);
        streams.insert(s);

        // Add welcome system message
        LiveChatMessage welcome = new LiveChatMessage();
        welcome.setId(MongoUtils.uuid());
        welcome.setStreamId(s.getId());
        welcome.setUserId("system");
        welcome.setUsername("Hệ thống");
        welcome.setRole("system");
        welcome.setType("SYSTEM");
        welcome.setContent("Chào mừng bạn đến với buổi phát trực tiếp của " + hostName + "! Hãy trò chuyện văn minh nhé.");
        welcome.setCreatedAt(now);
        chats.insert(welcome);

        // Notify followers + admin panel asynchronously via InternalEventClient
        events.notifyLiveStarted(s.getId(), s.getTitle(), hostId, hostName);
        events.publishAdminEvent(new AdminEvent.LiveStarted(s.getId(), s.getTitle(), hostName));

        return new LiveDetailResponse(toDto(s), List.of(LiveChatDto.from(welcome)), null, true, s.getStreamKey());
    }

    public LiveStreamDto update(AuthUser me, String streamId, UpdateLiveRequest req) {
        LiveStream s = requireHostOrAdmin(me, streamId);
        Update update = new Update();
        if (req.title() != null && !req.title().isBlank()) {
            s.setTitle(req.title().trim());
            update.set("title", s.getTitle());
        }
        if (req.description() != null) {
            s.setDescription(req.description().trim());
            update.set("description", s.getDescription());
        }
        if (req.category() != null && !req.category().isBlank()) {
            s.setCategory(req.category().trim());
            update.set("category", s.getCategory());
        }
        if (req.tags() != null) {
            List<String> cleaned = cleanTags(req.tags());
            s.setTags(cleaned);
            update.set("tags", cleaned);
        }
        if (req.chatEnabled() != null) {
            s.setChatEnabled(req.chatEnabled());
            update.set("chat_enabled", req.chatEnabled());
        }
        if (req.streamUrl() != null) {
            s.setStreamUrl(req.streamUrl().trim());
            update.set("stream_url", s.getStreamUrl());
        }
        mongo.updateFirst(Query.query(Criteria.where("id").is(streamId)), update, LiveStream.class);

        LiveStreamDto dto = toDto(s);
        roomManager.broadcast(streamId, Map.of("type", "live:updated", "stream", dto));
        return dto;
    }

    public LiveStreamDto end(AuthUser me, String streamId) {
        LiveStream s = requireHostOrAdmin(me, streamId);
        Date now = new Date();
        s.setStatus("ENDED");
        s.setEndedAt(now);
        mongo.updateFirst(Query.query(Criteria.where("id").is(streamId)),
                new Update().set("status", "ENDED").set("ended_at", now), LiveStream.class);

        roomManager.broadcast(streamId, Map.of("type", "live:ended", "streamId", streamId, "endedAt", now));
        events.publishAdminEvent(new AdminEvent.LiveEnded(streamId, s.getTitle()));
        return toDto(s);
    }

    public Map<String, Object> like(String streamId) {
        LiveStream updated = mongo.findAndModify(
                Query.query(Criteria.where("id").is(streamId)),
                new Update().inc("like_count", 1),
                FindAndModifyOptions.options().returnNew(true),
                LiveStream.class);
        if (updated == null) throw ApiException.notFound("Phiên phát trực tiếp không tồn tại");
        Map<String, Object> payload = Map.of(
                "type", "live:like",
                "streamId", streamId,
                "likeCount", updated.getLikeCount());
        roomManager.broadcast(streamId, payload);
        return payload;
    }

    public List<LiveChatDto> getChat(String streamId) {
        List<LiveChatMessage> raw = new ArrayList<>(
                chats.findByStreamIdOrderByCreatedAtDesc(streamId, PageRequest.of(0, 100)));
        Collections.reverse(raw);
        return raw.stream().map(LiveChatDto::from).toList();
    }

    public LiveChatDto postChat(AuthUser me, String streamId, LiveChatRequest req) {
        LiveStream s = streams.findOneById(streamId)
                .orElseThrow(() -> ApiException.notFound("Phiên phát trực tiếp không tồn tại"));
        if (!s.isChatEnabled() && !me.id().equals(s.getHostId()) && !"admin".equals(me.role())) {
            throw ApiException.badRequest("Chủ kênh đã tạm tắt chat cho phiên LIVE này");
        }
        InternalEventClient.UserSummary sender = events.fetchUserById(me.id());

        boolean isSuperChat = "SUPER_CHAT".equalsIgnoreCase(req.type()) && req.amount() != null && req.amount() >= 10_000;
        long amount = isSuperChat ? Math.min(req.amount(), 5_000_000L) : 0L;

        LiveChatMessage m = new LiveChatMessage();
        m.setId(MongoUtils.uuid());
        m.setStreamId(streamId);
        m.setUserId(me.id());
        m.setUsername(sender != null && !sender.username().isBlank() ? sender.username() : me.username());
        m.setAvatar(sender != null && !sender.avatar().isBlank() ? sender.avatar() : "/default-avatar.png");
        m.setRole(me.id().equals(s.getHostId()) ? "host" : ("admin".equals(me.role()) ? "admin" : "viewer"));
        m.setContent(req.content().trim());
        m.setType(isSuperChat ? "SUPER_CHAT" : "CHAT");
        m.setAmount(amount);
        m.setColor(isSuperChat ? superChatColor(amount) : null);
        m.setPinned(false);
        m.setCreatedAt(new Date());
        chats.insert(m);

        LiveChatDto dto = LiveChatDto.from(m);
        roomManager.broadcast(streamId, Map.of("type", "chat:new", "streamId", streamId, "message", dto));
        return dto;
    }

    public LiveChatDto pinChat(AuthUser me, String streamId, String msgId) {
        requireHostOrAdmin(me, streamId);
        LiveChatMessage target = chats.findOneById(msgId)
                .filter(m -> streamId.equals(m.getStreamId()))
                .orElseThrow(() -> ApiException.notFound("Tin nhắn không tồn tại"));

        mongo.updateMulti(Query.query(Criteria.where("stream_id").is(streamId).and("pinned").is(true)),
                Update.update("pinned", false), LiveChatMessage.class);
        target.setPinned(true);
        mongo.updateFirst(Query.query(Criteria.where("id").is(msgId)), Update.update("pinned", true), LiveChatMessage.class);

        LiveChatDto dto = LiveChatDto.from(target);
        roomManager.broadcast(streamId, Map.of("type", "chat:pinned", "streamId", streamId, "message", dto));
        return dto;
    }

    public void deleteChat(AuthUser me, String streamId, String msgId) {
        requireHostOrAdmin(me, streamId);
        chats.deleteOneByIdAndStreamId(msgId, streamId);
        roomManager.broadcast(streamId, Map.of("type", "chat:deleted", "streamId", streamId, "messageId", msgId));
    }

    public LiveStreamDto uploadThumbnail(AuthUser me, String streamId, MultipartFile thumb) throws IOException {
        LiveStream s = requireHostOrAdmin(me, streamId);
        if (thumb == null || thumb.isEmpty()) throw ApiException.badRequest("Vui lòng chọn ảnh thumbnail");
        FileStorage.checkType(thumb, "thumb");
        String storedUrl = fileStorage.store(thumb, "thumb");
        s.setThumbnail(storedUrl);
        mongo.updateFirst(Query.query(Criteria.where("id").is(streamId)),
                Update.update("thumbnail", storedUrl), LiveStream.class);
        return toDto(s);
    }

    public List<LiveStreamDto> myStreams(AuthUser me) {
        return streams.findByHostIdOrderByCreatedAtDesc(me.id()).stream().map(this::toDto).toList();
    }

    private LiveStream requireHostOrAdmin(AuthUser me, String streamId) {
        LiveStream s = streams.findOneById(streamId)
                .orElseThrow(() -> ApiException.notFound("Phiên phát trực tiếp không tồn tại"));
        if (!me.id().equals(s.getHostId()) && !"admin".equals(me.role())) {
            throw ApiException.forbidden("Bạn không có quyền quản lý phiên phát trực tiếp này");
        }
        return s;
    }

    private LiveStreamDto toDto(LiveStream s) {
        int liveViewers = roomManager.getViewerCount(s.getId());
        boolean broadcasterOnline = "LIVE".equals(s.getStatus())
                && (!"WEBRTC".equals(s.getStreamMode()) || roomManager.isBroadcasterOnline(s.getId()));
        return LiveStreamDto.from(s, liveViewers, broadcasterOnline);
    }

    static String normalizeMode(String mode, String streamUrl) {
        if ("HLS".equalsIgnoreCase(mode)) return "HLS";
        if ("DEMO".equalsIgnoreCase(mode)) return "DEMO";
        if (streamUrl != null && !streamUrl.isBlank() && (mode == null || mode.isBlank())) return "HLS";
        return "WEBRTC";
    }

    static List<String> cleanTags(List<String> tags) {
        if (tags == null) return List.of();
        return tags.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(t -> !t.isEmpty())
                .map(t -> t.startsWith("#") ? t.substring(1) : t)
                .distinct()
                .limit(8)
                .toList();
    }
}
