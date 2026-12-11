package com.yt.backend.controller;

import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.dto.membership.*;
import com.yt.backend.dto.payment.RevenueResponse;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.service.PaymentService;
import com.yt.backend.service.PgMembershipService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Hoi vien kenh (backed by PostgreSQL `payment_db`):
 *   GET /api/channels/{id}/membership
 *   /api/studio/membership/tiers[/{tierId}]
 *   GET /api/studio/membership/members
 *   GET /api/studio/revenue
 */
@RestController
@RequestMapping("/api")
public class MembershipController {

    private final PgMembershipService membershipService;
    private final PaymentService paymentService;
    private final InternalEventClient internal;

    public MembershipController(PgMembershipService membershipService, PaymentService paymentService,
                                InternalEventClient internal) {
        this.membershipService = membershipService;
        this.paymentService = paymentService;
        this.internal = internal;
    }

    @GetMapping("/channels/{id}/membership")
    public ChannelMembershipResponse channel(@AuthenticationPrincipal AuthUser user, @PathVariable String id) {
        if (internal.fetchUserById(id) == null) throw ApiException.notFound("Không tìm thấy kênh");
        return membershipService.channelInfo(id, user == null ? null : user.id());
    }

    @GetMapping("/studio/membership/tiers")
    @PreAuthorize("isAuthenticated()")
    public TiersResponse tiers(@AuthenticationPrincipal AuthUser me) {
        return new TiersResponse(membershipService.listTiers(me.id(), true), new TiersResponse.Limits(
                PgMembershipService.MAX_TIERS, PgMembershipService.PRICE_MIN, PgMembershipService.PRICE_MAX));
    }

    @PostMapping("/studio/membership/tiers")
    @PreAuthorize("isAuthenticated()")
    public TierResponse createTier(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody TierRequest body) {
        return membershipService.createTier(me.id(), body);
    }

    @PatchMapping("/studio/membership/tiers/{tierId}")
    @PreAuthorize("isAuthenticated()")
    public TierResponse updateTier(@AuthenticationPrincipal AuthUser me, @PathVariable String tierId,
                                   @Valid @RequestBody TierUpdateRequest body) {
        return membershipService.updateTier(me.id(), tierId, body);
    }

    @DeleteMapping("/studio/membership/tiers/{tierId}")
    @PreAuthorize("isAuthenticated()")
    public DeleteTierResponse deleteTier(@AuthenticationPrincipal AuthUser me, @PathVariable String tierId) {
        return membershipService.deleteTier(me.id(), tierId);
    }

    @GetMapping("/studio/membership/members")
    @PreAuthorize("isAuthenticated()")
    public MembersResponse members(@AuthenticationPrincipal AuthUser me) {
        return new MembersResponse(membershipService.listMembers(me.id()));
    }

    @GetMapping("/studio/revenue")
    @PreAuthorize("isAuthenticated()")
    public RevenueResponse revenue(@AuthenticationPrincipal AuthUser me) {
        return paymentService.creatorRevenue(me.id());
    }
}
