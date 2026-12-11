package com.yt.backend.controller;

import com.yt.backend.internal.InternalSecurity;
import com.yt.backend.service.PgMembershipService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Internal membership endpoints backed by PostgreSQL `payment_db`.
 * Invoked by video-service (members-only video gating, comment badges) and admin-service (user deletion).
 */
@RestController
@RequestMapping("/internal/membership")
public class InternalPaymentController {

    private final PgMembershipService memberships;
    private final InternalSecurity security;

    public InternalPaymentController(PgMembershipService memberships, InternalSecurity security) {
        this.memberships = memberships;
        this.security = security;
    }

    public record ActiveTiersReq(String channelId, List<String> userIds) {}

    @GetMapping("/is-member")
    public Map<String, Object> isMember(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam String userId,
            @RequestParam String channelId) {
        security.verify(secret);
        return Map.of("member", memberships.isMember(userId, channelId));
    }

    @GetMapping("/has-active-tier")
    public Map<String, Object> hasActiveTier(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestParam String channelId) {
        security.verify(secret);
        return Map.of("hasActiveTier", memberships.hasActiveTier(channelId));
    }

    @PostMapping("/active-tier-names")
    public Map<String, String> activeTierNames(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody ActiveTiersReq req) {
        security.verify(secret);
        if (req == null) return Map.of();
        return memberships.activeTierNames(req.channelId(), req.userIds());
    }

    @DeleteMapping("/user/{userId}")
    public Map<String, Object> removeUser(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @PathVariable String userId) {
        security.verify(secret);
        memberships.removeUser(userId);
        return Map.of("ok", true);
    }
}
