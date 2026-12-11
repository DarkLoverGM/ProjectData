package com.yt.backend.controller;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.dto.comment.CommentReportDto;
import com.yt.backend.dto.comment.ReportCommentRequest;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.service.CommentService;
import com.yt.backend.websocket.AdminEvent;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Legacy comment report route preserved for backwards compatibility. */
@RestController
@RequestMapping("/api")
@PreAuthorize("isAuthenticated()")
public class CommentModerationController {

    private final CommentService commentService;
    private final InternalEventClient events;

    public CommentModerationController(CommentService commentService, InternalEventClient events) {
        this.commentService = commentService;
        this.events = events;
    }

    @PostMapping("/blockComment/{commentId}/{videoId}")
    public ResponseEntity<CommentReportDto> reportComment(@AuthenticationPrincipal AuthUser me, @PathVariable String videoId,
                                                          @Valid @RequestBody ReportCommentRequest body) {
        if (body.commentId() == null || body.commentId().isEmpty()) throw ApiException.badRequest("commentId is required");
        if (body.reason() == null || body.reason().isEmpty()) throw ApiException.badRequest("Reason is required");
        if (commentService.getCommentById(body.commentId()) == null) throw ApiException.notFound("Bình luận không tồn tại");
        CommentReportDto report = commentService.reportComment(body.commentId(), me.id(), videoId, body.reason(), body.detail());
        events.publishAdminEvent(new AdminEvent.CommentReported(report.id(), body.commentId(), videoId, report.reason()));
        return ResponseEntity.status(201).body(report);
    }
}
