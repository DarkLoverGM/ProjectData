package com.yt.backend.controller;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.dto.studio.*;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.service.StudioService;
import com.yt.backend.websocket.AdminEvent;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Trang Studio cua nguoi dang (src/pages/Studio.js), controllers/StudioController.js.
 * Chi thao tac tren video cua chinh minh (service kiem tra user_id).
 */
@RestController
@RequestMapping("/api/studio")
@PreAuthorize("isAuthenticated()")
public class StudioController {

    private final StudioService studioService;
    private final InternalEventClient events;

    public StudioController(StudioService studioService, InternalEventClient events) {
        this.studioService = studioService;
        this.events = events;
    }

    @GetMapping("/videos")
    public StudioListResponse list(@AuthenticationPrincipal AuthUser me) {
        return studioService.listVideos(me.id());
    }

    @GetMapping("/videos/{id}")
    public StudioVideoDetail get(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return studioService.getVideo(me.id(), id);
    }

    /** multipart: title, description, tags (chuoi JSON), membersOnly ("true" / "false"), thumb (tuy chon) */
    @PatchMapping("/videos/{id}")
    public StudioVideoResponse update(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                      @Valid @ModelAttribute UpdateVideoRequest body,
                                      @RequestParam(required = false) MultipartFile thumb,
                                      @RequestParam(required = false) MultipartFile video) throws IOException {
        if (video != null && !video.isEmpty()) throw ApiException.badRequest("Thay file video dùng /videos/:id/media");
        VideoController.checkFiles(null, thumb, "main");
        return studioService.updateDetails(me.id(), id, body, thumb);
    }

    /** multipart: video (bat buoc), thumb (tuy chon), compress (tuy chon: compact|balanced|high|none) */
    @PostMapping("/videos/{id}/media")
    public StudioVideoResponse replaceMedia(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                           @RequestParam(required = false) MultipartFile video,
                                           @RequestParam(required = false) MultipartFile thumb,
                                           @RequestParam(required = false) String compress) throws IOException {
        StudioVideoDetail current = studioService.getVideo(me.id(), id);
        VideoController.checkFiles(video, thumb, current.videoGroup());
        StudioVideoResponse result = studioService.replaceMedia(me, id, video, thumb);
        if (video != null && !video.isEmpty() && result.video() != null) {
            studioService.enqueueCompression(id, result.video().src(), current.videoGroup(), compress, video.getSize());
        }
        events.publishAdminEvent(new AdminEvent.VideoMedia(id, me.username()));
        return result;
    }

    public record CompressRequest(String preset) {}

    /** Nen lai 1 video bat ky trong Studio: body { preset?: "compact" | "balanced" | "high" } */
    @PostMapping("/videos/{id}/compress")
    public java.util.Map<String, Object> compress(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                  @RequestBody(required = false) CompressRequest body) {
        var compression = studioService.requestCompression(me.id(), id, body == null ? "balanced" : body.preset());
        return java.util.Map.of("success", true, "compression", compression);
    }

    /** body { content, resubmit? } */
    @PostMapping("/videos/{id}/messages")
    public MessageItemResponse sendMessage(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                           @Valid @RequestBody MessageRequest body) {
        MessageItemResponse result = studioService.sendMessage(me, id, body.content(), Boolean.TRUE.equals(body.resubmit()));
        // Admin dang mo man duyet video nay thay tin ngay (chat realtime), admin khac thay so "can phan hoi" tang
        events.publishAdminEvent(new AdminEvent.VideoMessage(result.item()));
        return result;
    }
}
