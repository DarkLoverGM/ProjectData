package com.yt.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.comment.CommentDto;
import com.yt.backend.entity.Library;
import com.yt.backend.entity.Video;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.internal.InternalSecurity;
import com.yt.backend.repository.LibraryRepository;
import com.yt.backend.repository.VideoRepository;
import com.yt.backend.service.CommentService;
import com.yt.backend.service.StudioService;
import com.yt.backend.websocket.Realtime;
import com.yt.backend.websocket.RealtimeEvent;
import com.yt.backend.websocket.UserRealtime;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Internal realtime, metadata & Super Thanks endpoints called by peer microservices. */
@RestController
@RequestMapping("/internal")
public class InternalRealtimeController {

    private final Realtime realtime;
    private final UserRealtime userRealtime;
    private final CommentService commentService;
    private final StudioService studioService;
    private final VideoRepository videos;
    private final LibraryRepository libraries;
    private final InternalSecurity security;

    public InternalRealtimeController(Realtime realtime, UserRealtime userRealtime,
                                      CommentService commentService, StudioService studioService,
                                      VideoRepository videos, LibraryRepository libraries, InternalSecurity security) {
        this.realtime = realtime;
        this.userRealtime = userRealtime;
        this.commentService = commentService;
        this.studioService = studioService;
        this.videos = videos;
        this.libraries = libraries;
        this.security = security;
    }

    public record EnsureLibraryReq(String userId, String username) {}

    public record BroadcastReq(String videoId, JsonNode event) {}
    public record UserEventReq(String userId, JsonNode event) {}
    public record CloseUserReq(String userId) {}
    public record BatchIdsReq(List<String> ids) {}
    public record SuperThanksReq(String videoId, String userId, String text, long amount, String orderId) {}
    public record CompressionCallbackReq(String status, String preset, String newSrc, Long originalSize,
                                         Long compressedSize, Integer savedPercent, Integer width, Integer height,
                                         Double duration, String codec, String hlsUrl, java.util.List<String> hlsQualities,
                                         String error) {}

    @PostMapping("/realtime/broadcast")
    public Map<String, Object> broadcast(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                         @RequestBody BroadcastReq req) {
        security.verify(secret);
        if (req.videoId() != null && req.event() != null) {
            realtime.broadcastRaw(req.videoId(), req.event());
        }
        return Map.of("ok", true);
    }

    @PostMapping("/realtime/user")
    public Map<String, Object> userEvent(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                         @RequestBody UserEventReq req) {
        security.verify(secret);
        if (req.userId() != null && req.event() != null) {
            userRealtime.sendRawTo(req.userId(), req.event());
        }
        return Map.of("ok", true);
    }

    @PostMapping("/realtime/close-user")
    public Map<String, Object> closeUser(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                         @RequestBody CloseUserReq req) {
        security.verify(secret);
        if (req.userId() != null) {
            userRealtime.closeUser(req.userId());
        }
        return Map.of("ok", true);
    }

    @PostMapping("/comments/super-thanks")
    public Map<String, Object> superThanks(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                           @RequestBody SuperThanksReq req) {
        security.verify(secret);
        CommentDto comment = commentService.postSuperThanks(req.videoId(), req.userId(), req.text(), req.amount(), req.orderId());
        realtime.broadcast(req.videoId(), new RealtimeEvent.CommentNew(req.videoId(), comment));
        return Map.of("ok", true, "commentId", comment.id());
    }

    @PostMapping("/videos/{videoId}/compression")
    public Map<String, Object> compressionCallback(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String videoId,
            @RequestBody CompressionCallbackReq req) {
        security.verify(secret);
        studioService.applyCompressionResult(
                videoId, req.status(), req.preset(), req.newSrc(),
                req.originalSize(), req.compressedSize(), req.savedPercent(),
                req.width(), req.height(), req.duration(), req.codec(),
                req.hlsUrl(), req.hlsQualities(), req.error());
        return Map.of("ok", true);
    }

    @PostMapping("/videos/batch-meta")
    public Map<String, InternalEventClient.VideoMeta> batchVideoMeta(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody BatchIdsReq req) {
        security.verify(secret);
        if (req == null || req.ids() == null || req.ids().isEmpty()) return Map.of();
        Map<String, InternalEventClient.VideoMeta> out = new LinkedHashMap<>();
        for (Video v : videos.findByIdIn(req.ids())) {
            if (v.getId() != null) {
                out.put(v.getId(), new InternalEventClient.VideoMeta(
                        v.getId(), v.getTitle(), v.getSlug(), v.getUserId(), v.getStatus()));
            }
        }
        return out;
    }

    @PostMapping("/videos/libraries/ensure")
    public Map<String, Object> ensureLibrary(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody EnsureLibraryReq req) {
        security.verify(secret);
        if (req != null && req.userId() != null && !req.userId().isBlank() && libraries.findByUserId(req.userId()).isEmpty()) {
            Library lib = new Library();
            lib.setId(MongoUtils.uuid());
            lib.setUserId(req.userId());
            lib.setLibraryName("Thư viện của " + (req.username() == null ? "" : req.username()));
            libraries.insert(lib);
        }
        return Map.of("ok", true);
    }
}
