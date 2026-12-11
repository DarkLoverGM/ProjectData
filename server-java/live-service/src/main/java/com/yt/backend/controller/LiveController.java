package com.yt.backend.controller;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.dto.SuccessResponse;
import com.yt.backend.dto.live.*;
import com.yt.backend.service.LiveService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** REST API for Live Streaming (/api/live/**). */
@RestController
@RequestMapping("/api/live")
public class LiveController {

    private final LiveService liveService;

    public LiveController(LiveService liveService) {
        this.liveService = liveService;
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return LiveService.CATEGORIES;
    }

    @GetMapping
    public LiveListResponse list(@RequestParam(required = false) String category,
                                 @RequestParam(required = false) String q) {
        return liveService.list(category, q);
    }

    @GetMapping("/my")
    @PreAuthorize("isAuthenticated()")
    public List<LiveStreamDto> myStreams(@AuthenticationPrincipal AuthUser me) {
        return liveService.myStreams(me);
    }

    @GetMapping("/{id}")
    public LiveDetailResponse detail(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return liveService.detail(id, me);
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<LiveDetailResponse> create(@AuthenticationPrincipal AuthUser me,
                                                     @Valid @RequestBody CreateLiveRequest body) {
        return ResponseEntity.status(201).body(liveService.create(me, body));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public LiveStreamDto update(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                @Valid @RequestBody UpdateLiveRequest body) {
        return liveService.update(me, id, body);
    }

    @PostMapping("/{id}/end")
    @PreAuthorize("isAuthenticated()")
    public LiveStreamDto end(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return liveService.end(me, id);
    }

    @PostMapping("/{id}/like")
    public Map<String, Object> like(@PathVariable String id) {
        return liveService.like(id);
    }

    @PostMapping("/{id}/thumbnail")
    @PreAuthorize("isAuthenticated()")
    public LiveStreamDto uploadThumbnail(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                         @RequestParam("thumb") MultipartFile thumb) throws IOException {
        return liveService.uploadThumbnail(me, id, thumb);
    }

    @GetMapping("/{id}/chat")
    public List<LiveChatDto> chatHistory(@PathVariable String id) {
        return liveService.getChat(id);
    }

    @PostMapping("/{id}/chat")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<LiveChatDto> postChat(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                @Valid @RequestBody LiveChatRequest body) {
        return ResponseEntity.status(201).body(liveService.postChat(me, id, body));
    }

    @PostMapping("/{id}/chat/{msgId}/pin")
    @PreAuthorize("isAuthenticated()")
    public LiveChatDto pinChat(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                               @PathVariable String msgId) {
        return liveService.pinChat(me, id, msgId);
    }

    @DeleteMapping("/{id}/chat/{msgId}")
    @PreAuthorize("isAuthenticated()")
    public SuccessResponse deleteChat(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                      @PathVariable String msgId) {
        liveService.deleteChat(me, id, msgId);
        return SuccessResponse.OK;
    }
}
