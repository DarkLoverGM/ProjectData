package com.yt.backend.service;

import com.yt.backend.internal.InternalEventClient;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;

/**
 * Cross-service Membership facade used by video-service and admin-service.
 * Delegates all reads/writes over internal HTTP to payment-service (backed by PostgreSQL `payment_db`),
 * enforcing strict Database-per-Service isolation.
 */
@Service
public class MembershipService {

    public static final int MAX_TIERS = 5;
    public static final long PRICE_MIN = 10_000;
    public static final long PRICE_MAX = 2_000_000;

    private final InternalEventClient internal;

    public MembershipService(InternalEventClient internal) {
        this.internal = internal;
    }

    public boolean isMember(String userId, String channelId) {
        return internal.checkIsMember(userId, channelId);
    }

    public boolean hasActiveTier(String channelId) {
        return internal.checkHasActiveTier(channelId);
    }

    public Map<String, String> activeTierNames(String channelId, Collection<String> userIds) {
        return internal.fetchActiveTierNames(channelId, userIds);
    }

    public void removeUser(String userId) {
        internal.deleteUserMemberships(userId);
    }
}
