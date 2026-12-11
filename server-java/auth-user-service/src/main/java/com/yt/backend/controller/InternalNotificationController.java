package com.yt.backend.controller;

import com.yt.backend.internal.InternalSecurity;
import com.yt.backend.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Internal notification endpoints invoked by video-service, payment-service, admin-service, and live-service. */
@RestController
@RequestMapping("/internal/notifications")
public class InternalNotificationController {

    private final NotificationService notifications;
    private final InternalSecurity security;

    public InternalNotificationController(NotificationService notifications, InternalSecurity security) {
        this.notifications = notifications;
        this.security = security;
    }

    public record SendReq(String userId, String title, String content, String link) {}
    public record BulkReq(List<String> userIds, String title, String content, String link) {}
    public record VideoReq(String videoTitle, String uploaderId) {}
    public record LiveReq(String streamId, String title, String hostId, String hostName) {}

    @PostMapping("/send")
    public Map<String, Object> send(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                    @RequestBody SendReq req) {
        security.verify(secret);
        notifications.send(req.userId(), req.title(), req.content(),
                req.link() == null || req.link().isEmpty() ? null : req.link());
        return Map.of("ok", true);
    }

    @PostMapping("/bulk")
    public Map<String, Object> bulk(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                    @RequestBody BulkReq req) {
        security.verify(secret);
        int sent = req.userIds() == null ? 0 : notifications.sendMany(req.userIds(), req.title(), req.content(),
                req.link() == null || req.link().isEmpty() ? null : req.link());
        return Map.of("ok", true, "sent", sent);
    }

    @PostMapping("/video")
    public Map<String, Object> video(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                     @RequestBody VideoReq req) {
        security.verify(secret);
        int sent = notifications.sendNotificationVideo(req.videoTitle(), req.uploaderId());
        return Map.of("ok", true, "sent", sent);
    }

    @PostMapping("/live")
    public Map<String, Object> live(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                    @RequestBody LiveReq req) {
        security.verify(secret);
        int sent = notifications.sendNotificationLive(req.streamId(), req.title(), req.hostId(), req.hostName());
        return Map.of("ok", true, "sent", sent);
    }
}
