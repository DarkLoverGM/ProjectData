package com.yt.backend.service;

import com.yt.backend.common.ApiException;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.membership.*;
import com.yt.backend.entity.Membership;
import com.yt.backend.entity.MembershipTier;
import com.yt.backend.internal.InternalEventClient;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

/**
 * PostgreSQL-backed Membership engine (`payment_db`) using lightweight Spring JDBC.
 * Uses ACID transactions and native PostgreSQL `ON CONFLICT (user_id, channel_id) DO UPDATE`.
 */
@Service
public class PgMembershipService {

    public static final int MAX_TIERS = MembershipService.MAX_TIERS;
    public static final long PRICE_MIN = MembershipService.PRICE_MIN;
    public static final long PRICE_MAX = MembershipService.PRICE_MAX;
    private static final long MONTH_MS = 30L * 24 * 60 * 60 * 1000;

    private static final RowMapper<MembershipTier> TIER_MAPPER = (rs, rowNum) -> {
        MembershipTier t = new MembershipTier();
        t.setId(rs.getString("id"));
        t.setChannelId(rs.getString("channel_id"));
        t.setName(rs.getString("name"));
        t.setPrice(rs.getLong("price"));
        t.setPerks(rs.getString("perks"));
        t.setActive(rs.getBoolean("active"));
        Timestamp c = rs.getTimestamp("created_at");
        Timestamp u = rs.getTimestamp("updated_at");
        t.setCreatedAt(c == null ? null : new Date(c.getTime()));
        t.setUpdatedAt(u == null ? null : new Date(u.getTime()));
        return t;
    };

    private static final RowMapper<Membership> MEMBERSHIP_MAPPER = (rs, rowNum) -> {
        Membership m = new Membership();
        m.setId(rs.getString("id"));
        m.setUserId(rs.getString("user_id"));
        m.setChannelId(rs.getString("channel_id"));
        m.setTierId(rs.getString("tier_id"));
        Timestamp s = rs.getTimestamp("started_at");
        Timestamp e = rs.getTimestamp("expires_at");
        Timestamp u = rs.getTimestamp("updated_at");
        m.setStartedAt(s == null ? null : new Date(s.getTime()));
        m.setExpiresAt(e == null ? null : new Date(e.getTime()));
        m.setUpdatedAt(u == null ? null : new Date(u.getTime()));
        return m;
    };

    private final JdbcClient jdbc;
    private final InternalEventClient internal;

    public PgMembershipService(JdbcClient jdbc, InternalEventClient internal) {
        this.jdbc = jdbc;
        this.internal = internal;
    }

    // ================= Tiers =================

    public List<TierDto> listTiers(String channelId, boolean includeHidden) {
        String sql = includeHidden
                ? "SELECT * FROM membership_tiers WHERE channel_id = ? ORDER BY price ASC"
                : "SELECT * FROM membership_tiers WHERE channel_id = ? AND active = TRUE ORDER BY price ASC";
        return jdbc.sql(sql).param(channelId).query(TIER_MAPPER).list()
                .stream().map(TierDto::from).toList();
    }

    public MembershipTier findTier(String tierId) {
        if (tierId == null || tierId.isBlank()) return null;
        return jdbc.sql("SELECT * FROM membership_tiers WHERE id = ?")
                .param(tierId).query(TIER_MAPPER).optional().orElse(null);
    }

    public Map<String, MembershipTier> findTiersByIds(Collection<String> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        List<String> clean = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) return Map.of();
        List<MembershipTier> rows = jdbc.sql("SELECT * FROM membership_tiers WHERE id IN (:ids)")
                .param("ids", clean).query(TIER_MAPPER).list();
        Map<String, MembershipTier> map = new HashMap<>();
        for (MembershipTier t : rows) map.put(t.getId(), t);
        return map;
    }

    private MembershipTier ownTier(String channelId, String tierId) {
        MembershipTier tier = findTier(tierId);
        if (tier == null || !channelId.equals(tier.getChannelId())) {
            throw ApiException.notFound("Không tìm thấy gói");
        }
        return tier;
    }

    private long countOnSale(String channelId) {
        Long n = jdbc.sql("SELECT COUNT(*) FROM membership_tiers WHERE channel_id = ? AND active = TRUE")
                .param(channelId).query(Long.class).single();
        return n == null ? 0L : n;
    }

    private boolean existsNameOnSale(String channelId, String name, String excludeId) {
        Long n = jdbc.sql("""
                SELECT COUNT(*) FROM membership_tiers
                WHERE channel_id = ? AND active = TRUE AND LOWER(name) = LOWER(?) AND id <> ?
                """)
                .params(channelId, name, excludeId == null ? "" : excludeId)
                .query(Long.class).single();
        return n != null && n > 0;
    }

    @Transactional
    public TierResponse createTier(String channelId, TierRequest req) {
        if (countOnSale(channelId) >= MAX_TIERS) {
            throw ApiException.badRequest("Mỗi kênh tối đa " + MAX_TIERS + " gói hội viên");
        }
        String name = req.name().trim();
        if (existsNameOnSale(channelId, name, "")) {
            throw ApiException.conflict("Kênh đã có gói tên này");
        }

        Timestamp now = Timestamp.from(Instant.now());
        String id = MongoUtils.uuid();
        String perks = req.perks() == null ? "" : req.perks().trim();
        jdbc.sql("""
                INSERT INTO membership_tiers (id, channel_id, name, price, perks, active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, TRUE, ?, ?)
                """)
                .params(id, channelId, name, req.price(), perks, now, now)
                .update();

        return new TierResponse(true, "Đã tạo gói hội viên", TierDto.from(findTier(id)));
    }

    @Transactional
    public TierResponse updateTier(String channelId, String tierId, TierUpdateRequest req) {
        MembershipTier tier = ownTier(channelId, tierId);
        if (req.name() != null && existsNameOnSale(channelId, req.name().trim(), tierId)) {
            throw ApiException.conflict("Kênh đã có gói tên này");
        }
        boolean reactivating = Boolean.TRUE.equals(req.active()) && !tier.isOnSale();
        if (reactivating && countOnSale(channelId) >= MAX_TIERS) {
            throw ApiException.badRequest("Mỗi kênh tối đa " + MAX_TIERS + " gói hội viên đang bán");
        }

        String name = req.name() != null ? req.name().trim() : tier.getName();
        long price = req.price() != null ? req.price() : tier.getPrice();
        String perks = req.perks() != null ? req.perks().trim() : (tier.getPerks() == null ? "" : tier.getPerks());
        boolean active = req.active() != null ? req.active() : tier.isOnSale();

        jdbc.sql("""
                UPDATE membership_tiers
                SET name = ?, price = ?, perks = ?, active = ?, updated_at = NOW()
                WHERE id = ? AND channel_id = ?
                """)
                .params(name, price, perks, active, tierId, channelId)
                .update();

        return new TierResponse(true, "Đã lưu gói", TierDto.from(findTier(tierId)));
    }

    @Transactional
    public DeleteTierResponse deleteTier(String channelId, String tierId) {
        ownTier(channelId, tierId);
        Long activeMembers = jdbc.sql("SELECT COUNT(*) FROM memberships WHERE tier_id = ? AND expires_at > NOW()")
                .param(tierId).query(Long.class).single();
        long count = activeMembers == null ? 0L : activeMembers;
        if (count > 0) {
            jdbc.sql("UPDATE membership_tiers SET active = FALSE, updated_at = NOW() WHERE id = ?")
                    .param(tierId).update();
            return new DeleteTierResponse(true, true,
                    "Gói đang có " + count + " hội viên nên chỉ được ẩn, họ vẫn giữ quyền lợi tới hết hạn");
        }
        jdbc.sql("DELETE FROM membership_tiers WHERE id = ? AND channel_id = ?")
                .params(tierId, channelId).update();
        return new DeleteTierResponse(true, false, "Đã xoá gói");
    }

    // ================= Memberships =================

    public Membership activeMembership(String userId, String channelId) {
        if (userId == null || channelId == null) return null;
        return jdbc.sql("""
                SELECT * FROM memberships
                WHERE user_id = ? AND channel_id = ? AND expires_at > NOW()
                """)
                .params(userId, channelId).query(MEMBERSHIP_MAPPER).optional().orElse(null);
    }

    public boolean isMember(String userId, String channelId) {
        if (userId == null || channelId == null) return false;
        Long n = jdbc.sql("SELECT COUNT(*) FROM memberships WHERE user_id = ? AND channel_id = ? AND expires_at > NOW()")
                .params(userId, channelId).query(Long.class).single();
        return n != null && n > 0;
    }

    public boolean hasActiveTier(String channelId) {
        return countOnSale(channelId) > 0;
    }

    /** Atomic upsert via PostgreSQL ON CONFLICT (user_id, channel_id) */
    @Transactional
    public Date extend(String userId, String channelId, String tierId, int months) {
        Membership current = jdbc.sql("SELECT * FROM memberships WHERE user_id = ? AND channel_id = ?")
                .params(userId, channelId).query(MEMBERSHIP_MAPPER).optional().orElse(null);

        long now = System.currentTimeMillis();
        boolean renewing = current != null && current.isActive();
        long base = renewing ? current.getExpiresAt().getTime() : now;
        Timestamp expires = new Timestamp(base + months * MONTH_MS);
        Timestamp started = renewing ? new Timestamp(current.getStartedAt().getTime()) : new Timestamp(now);
        Timestamp updated = new Timestamp(now);

        jdbc.sql("""
                INSERT INTO memberships (id, user_id, channel_id, tier_id, started_at, expires_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, channel_id) DO UPDATE SET
                    tier_id = EXCLUDED.tier_id,
                    started_at = CASE WHEN memberships.expires_at > NOW() THEN memberships.started_at ELSE EXCLUDED.started_at END,
                    expires_at = EXCLUDED.expires_at,
                    updated_at = EXCLUDED.updated_at
                """)
                .params(MongoUtils.uuid(), userId, channelId, tierId, started, expires, updated)
                .update();
        return new Date(expires.getTime());
    }

    public ChannelMembershipResponse channelInfo(String channelId, String viewerId) {
        Membership mine = activeMembership(viewerId, channelId);
        ChannelMembershipResponse.MyMembership my = null;
        if (mine != null) {
            MembershipTier tier = findTier(mine.getTierId());
            my = new ChannelMembershipResponse.MyMembership(
                    mine.getTierId(), tier == null ? null : tier.getName(), mine.getStartedAt(), mine.getExpiresAt());
        }
        Long memberCount = jdbc.sql("SELECT COUNT(*) FROM memberships WHERE channel_id = ? AND expires_at > NOW()")
                .param(channelId).query(Long.class).single();
        return new ChannelMembershipResponse(
                channelId, listTiers(channelId, false), memberCount == null ? 0L : memberCount, my, channelId.equals(viewerId));
    }

    public Map<String, String> activeTierNames(String channelId, Collection<String> userIds) {
        Map<String, String> out = new HashMap<>();
        if (channelId == null || userIds == null || userIds.isEmpty()) return out;
        List<String> clean = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (clean.isEmpty()) return out;

        jdbc.sql("""
                SELECT m.user_id, COALESCE(t.name, 'Hội viên') AS tier_name
                FROM memberships m
                LEFT JOIN membership_tiers t ON t.id = m.tier_id
                WHERE m.channel_id = :channelId AND m.user_id IN (:userIds) AND m.expires_at > NOW()
                """)
                .param("channelId", channelId)
                .param("userIds", clean)
                .query((rs, rowNum) -> {
                    out.put(rs.getString("user_id"), rs.getString("tier_name"));
                    return null;
                }).list();
        return out;
    }

    public List<MemberDto> listMembers(String channelId) {
        List<Membership> rows = jdbc.sql("""
                SELECT * FROM memberships
                WHERE channel_id = ? AND expires_at > NOW()
                ORDER BY expires_at ASC
                """)
                .param(channelId).query(MEMBERSHIP_MAPPER).list();
        if (rows.isEmpty()) return List.of();

        Map<String, InternalEventClient.UserSummary> userMap = internal.fetchUsersByIds(
                rows.stream().map(Membership::getUserId).toList());
        Map<String, MembershipTier> tierMap = findTiersByIds(
                rows.stream().map(Membership::getTierId).toList());

        return rows.stream().map(m -> {
            InternalEventClient.UserSummary u = userMap.get(m.getUserId());
            MembershipTier t = tierMap.get(m.getTierId());
            return new MemberDto(
                    m.getUserId(),
                    u == null ? null : u.username(),
                    u == null ? null : u.avatar(),
                    t == null ? null : t.getName(),
                    m.getStartedAt(),
                    m.getExpiresAt());
        }).toList();
    }

    public List<MyMembershipDto> myMemberships(String userId) {
        List<Membership> rows = jdbc.sql("""
                SELECT * FROM memberships
                WHERE user_id = ? AND expires_at > NOW()
                ORDER BY expires_at ASC
                """)
                .param(userId).query(MEMBERSHIP_MAPPER).list();
        if (rows.isEmpty()) return List.of();

        Map<String, InternalEventClient.UserSummary> channels = internal.fetchUsersByIds(
                rows.stream().map(Membership::getChannelId).toList());
        Map<String, MembershipTier> tierMap = findTiersByIds(
                rows.stream().map(Membership::getTierId).toList());

        return rows.stream().map(m -> {
            InternalEventClient.UserSummary c = channels.get(m.getChannelId());
            MembershipTier t = tierMap.get(m.getTierId());
            return new MyMembershipDto(
                    m.getChannelId(),
                    c == null ? null : c.username(),
                    c == null ? null : c.avatar(),
                    m.getTierId(),
                    t == null ? null : t.getName(),
                    t == null || t.getPrice() == null ? 0 : t.getPrice(),
                    m.getStartedAt(),
                    m.getExpiresAt());
        }).toList();
    }

    @Transactional
    public void removeUser(String userId) {
        jdbc.sql("DELETE FROM memberships WHERE user_id = ? OR channel_id = ?").params(userId, userId).update();
        jdbc.sql("DELETE FROM membership_tiers WHERE channel_id = ?").param(userId).update();
    }
}
