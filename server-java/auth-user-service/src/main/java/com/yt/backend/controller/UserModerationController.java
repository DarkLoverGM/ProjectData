package com.yt.backend.controller;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.dto.MessageResponse;
import com.yt.backend.dto.user.ReportUserRequest;
import com.yt.backend.entity.UserReport;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.service.UserService;
import com.yt.backend.websocket.AdminEvent;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Legacy user block & report routes preserved for backwards compatibility. */
@RestController
@RequestMapping("/api")
@PreAuthorize("isAuthenticated()")
public class UserModerationController {

    private final UserService userService;
    private final InternalEventClient events;

    public UserModerationController(UserService userService, InternalEventClient events) {
        this.userService = userService;
        this.events = events;
    }

    @PostMapping("/blockUser/{id}")
    public MessageResponse block(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return userService.blockUser(me.id(), id);
    }

    @DeleteMapping("/blockUser/{id}")
    public MessageResponse unblock(@AuthenticationPrincipal AuthUser me, @PathVariable String id) {
        return userService.unblockUser(me.id(), id);
    }

    @PostMapping("/report/user/{id}")
    public ResponseEntity<MessageResponse> reportUser(@AuthenticationPrincipal AuthUser me, @PathVariable String id,
                                                      @Valid @RequestBody ReportUserRequest body) {
        UserReport report = userService.reportUser(me.id(), id, body.reason(), body.detail());
        events.publishAdminEvent(new AdminEvent.UserReported(report.getId(), id, report.getReason()));
        return ResponseEntity.status(201).body(MessageResponse.ok("Report submitted"));
    }
}
