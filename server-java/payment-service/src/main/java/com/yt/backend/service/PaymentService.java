package com.yt.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.common.MongoUtils;
import com.yt.backend.dto.Paging;
import com.yt.backend.dto.payment.*;
import com.yt.backend.entity.Membership;
import com.yt.backend.entity.MembershipTier;
import com.yt.backend.entity.Order;
import com.yt.backend.dto.video.VideoDto;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.payment.PaymentProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * PostgreSQL-backed Payment engine (`payment_db`) using lightweight Spring JDBC.
 * Uses atomic `UPDATE ... WHERE status IN ('pending','failed') RETURNING *` for idempotent callbacks
 * and PostgreSQL `JSONB` metadata storage for provider callback audit payloads.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    public static final int PLATFORM_FEE_PERCENT = 30;
    public static final long SUPER_THANKS_MIN = 10_000;
    public static final long SUPER_THANKS_MAX = 5_000_000;
    public static final List<Long> SUPER_THANKS_PRESETS = List.of(10_000L, 20_000L, 50_000L, 100_000L, 200_000L, 500_000L);
    private static final int MESSAGE_MAX = 200;
    private static final int MAX_PENDING = 5;
    private static final Map<Integer, Integer> MONTH_DISCOUNTS = new LinkedHashMap<>();

    static {
        MONTH_DISCOUNTS.put(1, 0);
        MONTH_DISCOUNTS.put(3, 0);
        MONTH_DISCOUNTS.put(6, 5);
        MONTH_DISCOUNTS.put(12, 10);
    }

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VI_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(VN);

    private static final RowMapper<Order> ORDER_MAPPER = (rs, rowNum) -> {
        Order o = new Order();
        o.setId(rs.getString("id"));
        o.setUserId(rs.getString("user_id"));
        o.setType(rs.getString("type"));
        o.setChannelId(rs.getString("channel_id"));
        o.setVideoId(rs.getString("video_id"));
        o.setTierId(rs.getString("tier_id"));
        o.setMonths(rs.getInt("months"));
        o.setAmount(rs.getLong("amount"));
        o.setMessage(rs.getString("message"));
        o.setProvider(rs.getString("provider"));
        o.setProviderTxn(rs.getString("provider_txn"));
        o.setStatus(rs.getString("status"));
        o.setNote(rs.getString("note"));
        o.setCommentId(rs.getString("comment_id"));
        Timestamp c = rs.getTimestamp("created_at");
        Timestamp p = rs.getTimestamp("paid_at");
        o.setCreatedAt(c == null ? null : new Date(c.getTime()));
        o.setPaidAt(p == null ? null : new Date(p.getTime()));
        return o;
    };

    private final JdbcClient jdbc;
    private final PgMembershipService memberships;
    private final InternalEventClient events;
    private final ObjectMapper mapper;
    private final Map<String, PaymentProvider> providers = new LinkedHashMap<>();

    public PaymentService(JdbcClient jdbc, PgMembershipService memberships, InternalEventClient events,
                          ObjectMapper mapper, List<PaymentProvider> providers) {
        this.jdbc = jdbc;
        this.memberships = memberships;
        this.events = events;
        this.mapper = mapper;
        providers.forEach(p -> this.providers.put(p.id(), p));
    }

    public enum CallbackOutcome { CONFIRMED, ALREADY_CONFIRMED, INVALID_SIGNATURE, ORDER_NOT_FOUND, AMOUNT_MISMATCH }

    public record CallbackResult(CallbackOutcome outcome, String orderId) {}

    static String money(long amount) {
        return String.format(Locale.forLanguageTag("vi-VN"), "%,d", amount) + "đ";
    }

    // ================= Pricing & Providers =================

    public List<ProviderDto> providers() {
        return providers.values().stream().map(p -> new ProviderDto(p.id(), p.label(), p.isConfigured())).toList();
    }

    public PricingResponse pricing() {
        List<PricingResponse.MonthOption> months = MONTH_DISCOUNTS.entrySet().stream()
                .map(e -> new PricingResponse.MonthOption(e.getKey(), e.getValue())).toList();
        return new PricingResponse(months,
                new PricingResponse.SuperThanks(SUPER_THANKS_MIN, SUPER_THANKS_MAX, SUPER_THANKS_PRESETS, MESSAGE_MAX),
                PLATFORM_FEE_PERCENT, providers());
    }

    static long membershipAmount(long monthlyPrice, int months) {
        long gross = monthlyPrice * months;
        long discounted = gross * (100 - MONTH_DISCOUNTS.getOrDefault(months, 0)) / 100;
        return discounted / 1000 * 1000;
    }

    // ================= Checkout =================

    public CheckoutResponse checkout(AuthUser user, CheckoutRequest req, String clientIp) {
        PaymentProvider provider = providers.get(req.provider());
        if (provider == null || !provider.isConfigured()) {
            throw ApiException.badRequest("Cổng thanh toán không khả dụng");
        }

        Timestamp cutoff = Timestamp.from(Instant.now().minusSeconds(Order.EXPIRES_MINUTES * 60L));
        Long pendingCount = jdbc.sql("""
                SELECT COUNT(*) FROM orders
                WHERE user_id = ? AND status = ? AND created_at > ?
                """)
                .params(user.id(), Order.Status.PENDING.code(), cutoff)
                .query(Long.class).single();
        if (pendingCount != null && pendingCount >= MAX_PENDING) {
            throw new ApiException(429, "Bạn có quá nhiều giao dịch chưa hoàn tất, vui lòng thử lại sau "
                    + Order.EXPIRES_MINUTES + " phút");
        }

        Order order;
        String description;
        if (Order.Type.MEMBERSHIP.code().equals(req.type())) {
            MembershipTier tier = memberships.findTier(req.tierId());
            if (tier == null || !tier.isOnSale()) {
                throw ApiException.notFound("Gói hội viên không tồn tại hoặc đã ngừng bán");
            }
            String channelId = tier.getChannelId();
            if (channelId.equals(user.id())) {
                throw ApiException.badRequest("Không thể tự tham gia hội viên kênh của mình");
            }
            if (req.months() == null || !MONTH_DISCOUNTS.containsKey(req.months())) {
                throw ApiException.badRequest("Số tháng không hợp lệ");
            }
            InternalEventClient.UserSummary channel = events.fetchUserById(channelId);
            if (channel == null) throw ApiException.notFound("Kênh không tồn tại");

            long total = membershipAmount(tier.getPrice(), req.months());
            order = Order.create(MongoUtils.uuid(), user.id(), Order.Type.MEMBERSHIP, channelId, null, tier.getId(),
                    req.months(), total, null, provider.id());
            description = "Hội viên " + tier.getName() + " kênh " + channel.username() + " - " + req.months() + " tháng";
        } else {
            InternalEventClient.VideoMeta video = req.videoId() == null ? null : events.fetchVideoById(req.videoId());
            if (video == null || video.status() == null || video.status() != VideoDto.STATUS_VISIBLE) {
                throw ApiException.notFound("Video không tồn tại");
            }
            String channelId = video.userId();
            if (user.id().equals(channelId)) {
                throw ApiException.badRequest("Không thể tự gửi Super Thanks cho video của mình");
            }
            Long amount = req.amount();
            if (amount == null || amount < SUPER_THANKS_MIN || amount > SUPER_THANKS_MAX) {
                throw ApiException.badRequest("Số tiền từ " + money(SUPER_THANKS_MIN) + " đến " + money(SUPER_THANKS_MAX));
            }
            if (amount % 1000 != 0) throw ApiException.badRequest("Số tiền phải là bội số của 1.000đ");

            order = Order.create(MongoUtils.uuid(), user.id(), Order.Type.SUPER_THANKS, channelId, video.id(), null, 0,
                    amount, req.message() == null ? "" : req.message().trim(), provider.id());
            description = "Super Thanks cho video " + video.title();
        }

        jdbc.sql("""
                INSERT INTO orders (id, user_id, type, channel_id, video_id, tier_id, months, amount,
                                    message, provider, status, created_at, metadata)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                """)
                .params(
                        order.getId(), order.getUserId(), order.getType(), order.getChannelId(),
                        order.getVideoId(), order.getTierId(), order.getMonths() == null ? 0 : order.getMonths(),
                        order.amountValue(), order.getMessage(), order.getProvider(), order.getStatus(),
                        Timestamp.from(order.getCreatedAt().toInstant()),
                        toJsonSafe(Map.of("clientIp", clientIp == null ? "" : clientIp, "description", description)))
                .update();

        try {
            String payUrl = provider.createPayUrl(order, description, clientIp);
            return new CheckoutResponse(true, order.getId(), payUrl, order.amountValue());
        } catch (IOException | RuntimeException e) {
            log.error("[payment] Không tạo được giao dịch {} qua {}: {}", order.getId(), provider.id(), e.getMessage());
            jdbc.sql("UPDATE orders SET status = ?, note = ? WHERE id = ?")
                    .params(Order.Status.FAILED.code(), "Không tạo được giao dịch: " + e.getMessage(), order.getId())
                    .update();
            throw new ApiException(502, "Không kết nối được tới " + provider.label() + ", vui lòng thử lại hoặc chọn cổng khác");
        }
    }

    // ================= Payment Gateway Callback =================

    @Transactional
    public CallbackResult handleCallback(String providerId, Map<String, String> params) {
        PaymentProvider provider = providers.get(providerId);
        if (provider == null || !provider.isConfigured()) {
            return new CallbackResult(CallbackOutcome.INVALID_SIGNATURE, null);
        }

        PaymentProvider.PaymentResult result = provider.verify(params);
        if (!result.validSignature()) {
            log.warn("[payment] Sai chữ ký từ {}: {}", providerId, params);
            return new CallbackResult(CallbackOutcome.INVALID_SIGNATURE, null);
        }

        Order order = result.orderId() == null ? null
                : jdbc.sql("SELECT * FROM orders WHERE id = ?").param(result.orderId()).query(ORDER_MAPPER).optional().orElse(null);
        if (order == null || !providerId.equals(order.getProvider())) {
            return new CallbackResult(CallbackOutcome.ORDER_NOT_FOUND, result.orderId());
        }
        if (order.statusEnum() == Order.Status.PAID) {
            return new CallbackResult(CallbackOutcome.ALREADY_CONFIRMED, order.getId());
        }
        if (result.amount() != order.amountValue()) {
            markFailed(order.getId(), "Số tiền cổng báo về (" + money(result.amount()) + ") không khớp đơn hàng");
            return new CallbackResult(CallbackOutcome.AMOUNT_MISMATCH, order.getId());
        }
        if (!result.success()) {
            markFailed(order.getId(), result.message());
            return new CallbackResult(CallbackOutcome.CONFIRMED, order.getId());
        }

        // Atomic PostgreSQL conditional update with RETURNING * -> guarantees idempotency across return + IPN
        Order paid = jdbc.sql("""
                UPDATE orders
                SET status = ?,
                    paid_at = NOW(),
                    provider_txn = ?,
                    note = NULL,
                    metadata = metadata || jsonb_build_object('callbackProvider', ?, 'txnId', COALESCE(?, ''))
                WHERE id = ? AND status IN (?, ?)
                RETURNING *
                """)
                .params(
                        Order.Status.PAID.code(),
                        result.transactionId(),
                        providerId,
                        result.transactionId(),
                        order.getId(),
                        Order.Status.PENDING.code(),
                        Order.Status.FAILED.code())
                .query(ORDER_MAPPER)
                .optional().orElse(null);

        if (paid == null) return new CallbackResult(CallbackOutcome.ALREADY_CONFIRMED, order.getId());

        try {
            fulfill(paid);
        } catch (RuntimeException e) {
            log.error("[payment] Đã nhận tiền nhưng kích hoạt quyền lợi lỗi, đơn {}", order.getId(), e);
            jdbc.sql("UPDATE orders SET note = ? WHERE id = ?")
                    .params("Lỗi kích hoạt quyền lợi: " + e.getMessage(), order.getId())
                    .update();
        }
        return new CallbackResult(CallbackOutcome.CONFIRMED, order.getId());
    }

    private void markFailed(String orderId, String note) {
        jdbc.sql("UPDATE orders SET status = ?, note = ? WHERE id = ? AND status = ?")
                .params(Order.Status.FAILED.code(), note, orderId, Order.Status.PENDING.code())
                .update();
    }

    private void fulfill(Order order) {
        InternalEventClient.UserSummary buyer = events.fetchUserById(order.getUserId());
        String buyerName = buyer != null && !buyer.username().isBlank() ? buyer.username() : "Một người xem";

        switch (order.typeEnum()) {
            case MEMBERSHIP -> {
                MembershipTier tier = memberships.findTier(order.getTierId());
                String tierName = tier == null ? "Hội viên" : tier.getName();
                Date expires = memberships.extend(order.getUserId(), order.getChannelId(), order.getTierId(), order.getMonths());
                InternalEventClient.UserSummary channel = events.fetchUserById(order.getChannelId());
                String channelName = channel == null ? "" : channel.username();
                events.sendNotification(order.getUserId(), "Tham gia hội viên thành công",
                        "Bạn là hội viên " + tierName + " của kênh " + channelName + " đến " + VI_DATE.format(expires.toInstant()), null);
                events.sendNotification(order.getChannelId(), "Hội viên mới",
                        buyerName + " đã tham gia gói " + tierName + " (" + order.getMonths() + " tháng, " + money(order.amountValue()) + ")", null);
            }
            case SUPER_THANKS -> {
                events.dispatchSuperThanksComment(order.getVideoId(), order.getUserId(), order.getMessage(),
                        order.amountValue(), order.getId());
                InternalEventClient.VideoMeta video = events.fetchVideoById(order.getVideoId());
                String title = video == null || video.title() == null ? "" : video.title();
                events.sendNotification(order.getChannelId(), "Super Thanks",
                        buyerName + " đã gửi " + money(order.amountValue()) + " cho video \"" + title + "\"", null);
                events.sendNotification(order.getUserId(), "Gửi Super Thanks thành công",
                        "Cảm ơn bạn đã ủng hộ video \"" + title + "\" " + money(order.amountValue()), null);
            }
        }
    }

    // ================= Read Orders =================

    private List<OrderDto> toDtos(List<Order> rows) {
        if (rows.isEmpty()) return List.of();
        Set<String> userIds = new HashSet<>();
        Set<String> tierIds = new HashSet<>();
        Set<String> videoIds = new HashSet<>();
        for (Order o : rows) {
            if (o.getUserId() != null) userIds.add(o.getUserId());
            if (o.getChannelId() != null) userIds.add(o.getChannelId());
            if (o.getTierId() != null) tierIds.add(o.getTierId());
            if (o.getVideoId() != null) videoIds.add(o.getVideoId());
        }

        Map<String, InternalEventClient.UserSummary> userMap = events.fetchUsersByIds(userIds);
        Map<String, MembershipTier> tierMap = memberships.findTiersByIds(tierIds);
        Map<String, InternalEventClient.VideoMeta> videoMap = events.fetchVideosByIds(videoIds);

        return rows.stream().map(o -> {
            InternalEventClient.UserSummary buyer = userMap.get(o.getUserId());
            InternalEventClient.UserSummary channel = userMap.get(o.getChannelId());
            MembershipTier tier = o.getTierId() == null ? null : tierMap.get(o.getTierId());
            InternalEventClient.VideoMeta video = o.getVideoId() == null ? null : videoMap.get(o.getVideoId());
            return new OrderDto(o.getId(), o.getType(), o.getChannelId(), o.getVideoId(), o.getTierId(),
                    o.getMonths() == null ? 0 : o.getMonths(), o.amountValue(), o.getMessage(), o.getProvider(),
                    o.effectiveStatus().code(), o.getNote(), o.getCreatedAt(), o.getPaidAt(), o.getUserId(),
                    buyer == null ? null : buyer.username(),
                    channel == null ? null : channel.username(),
                    channel == null ? null : channel.avatar(),
                    tier == null ? null : tier.getName(),
                    video == null ? null : video.title(),
                    video == null ? null : video.slug(),
                    o.getProviderTxn(), null);
        }).toList();
    }

    public OrderDto getOrder(AuthUser user, String orderId) {
        Order order = jdbc.sql("SELECT * FROM orders WHERE id = ?")
                .param(orderId).query(ORDER_MAPPER).optional()
                .filter(o -> user.id().equals(o.getUserId()) || "admin".equals(user.role()))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy giao dịch"));
        OrderDto dto = toDtos(List.of(order)).get(0);
        if (order.typeEnum() == Order.Type.MEMBERSHIP && order.statusEnum() == Order.Status.PAID) {
            Membership m = memberships.activeMembership(order.getUserId(), order.getChannelId());
            dto = dto.withMembershipExpiresAt(m == null ? null : m.getExpiresAt());
        }
        return dto;
    }

    public MyOrdersResponse myOrders(String userId, Paging p) {
        Long total = jdbc.sql("SELECT COUNT(*) FROM orders WHERE user_id = ?")
                .param(userId).query(Long.class).single();
        int offset = (p.page() - 1) * p.size();
        List<Order> rows = jdbc.sql("""
                SELECT * FROM orders
                WHERE user_id = ?
                ORDER BY created_at DESC
                LIMIT ? OFFSET ?
                """)
                .params(userId, p.size(), offset).query(ORDER_MAPPER).list();
        return new MyOrdersResponse(toDtos(rows), total == null ? 0L : total, p.page(), p.size(),
                memberships.myMemberships(userId));
    }

    // ================= Creator Revenue (Studio) =================

    public RevenueResponse creatorRevenue(String channelId) {
        List<Order> paid = jdbc.sql("""
                SELECT * FROM orders
                WHERE channel_id = ? AND status = ?
                ORDER BY paid_at DESC NULLS LAST, created_at DESC
                """)
                .params(channelId, Order.Status.PAID.code()).query(ORDER_MAPPER).list();

        long gross = 0, membershipGross = 0, superThanksGross = 0, superThanksCount = 0;
        Map<YearMonth, long[]> monthly = new TreeMap<>();
        YearMonth now = YearMonth.now(VN);
        for (int i = 5; i >= 0; i--) monthly.put(now.minusMonths(i), new long[2]);

        for (Order o : paid) {
            long amount = o.amountValue();
            boolean isMembership = o.typeEnum() == Order.Type.MEMBERSHIP;
            gross += amount;
            if (isMembership) membershipGross += amount;
            else {
                superThanksGross += amount;
                superThanksCount++;
            }
            if (o.getPaidAt() != null) {
                long[] bucket = monthly.get(YearMonth.from(o.getPaidAt().toInstant().atZone(VN)));
                if (bucket != null) bucket[isMembership ? 0 : 1] += amount;
            }
        }

        List<RevenueResponse.Month> series = monthly.entrySet().stream().map(e -> new RevenueResponse.Month(
                e.getKey().toString(), e.getValue()[0], e.getValue()[1], e.getValue()[0] + e.getValue()[1])).toList();
        return new RevenueResponse(
                new RevenueResponse.Summary(gross, gross * (100 - PLATFORM_FEE_PERCENT) / 100, membershipGross,
                        superThanksGross, superThanksCount, paid.size(), memberships.listMembers(channelId).size()),
                PLATFORM_FEE_PERCENT, series, toDtos(paid.subList(0, Math.min(20, paid.size()))));
    }

    // ================= Admin Payments (SQL filtering & aggregation) =================

    public AdminPaymentsResponse adminList(String search, String status, String provider, String type, Paging p) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        Timestamp cutoff = Timestamp.from(Instant.now().minusSeconds(Order.EXPIRES_MINUTES * 60L));

        Order.Status s = Order.Status.of(status);
        if (s != null) {
            switch (s) {
                case PENDING -> {
                    where.append(" AND status = 'pending' AND created_at >= :cutoff ");
                    params.put("cutoff", cutoff);
                }
                case EXPIRED -> {
                    where.append(" AND status = 'pending' AND created_at < :cutoff ");
                    params.put("cutoff", cutoff);
                }
                default -> {
                    where.append(" AND status = :status ");
                    params.put("status", s.code());
                }
            }
        }
        if (provider != null && !provider.isEmpty()) {
            where.append(" AND provider = :provider ");
            params.put("provider", provider);
        }
        if (Order.Type.of(type) != null) {
            where.append(" AND type = :type ");
            params.put("type", type);
        }
        if (search != null && !search.isBlank()) {
            String q = search.trim();
            List<String> matchedUsers = events.searchUserIds(q);
            params.put("q", q);
            if (matchedUsers.isEmpty()) {
                where.append(" AND (id = :q OR provider_txn = :q) ");
            } else {
                params.put("uids", matchedUsers);
                where.append(" AND (id = :q OR provider_txn = :q OR user_id IN (:uids) OR channel_id IN (:uids)) ");
            }
        }

        JdbcClient.StatementSpec countSpec = jdbc.sql("SELECT COUNT(*) FROM orders" + where);
        for (var e : params.entrySet()) countSpec = countSpec.param(e.getKey(), e.getValue());
        Long total = countSpec.query(Long.class).single();

        int offset = (p.page() - 1) * p.size();
        JdbcClient.StatementSpec listSpec = jdbc.sql(
                "SELECT * FROM orders" + where + " ORDER BY created_at DESC LIMIT :limit OFFSET :offset");
        for (var e : params.entrySet()) listSpec = listSpec.param(e.getKey(), e.getValue());
        listSpec = listSpec.param("limit", p.size()).param("offset", offset);
        List<Order> rows = listSpec.query(ORDER_MAPPER).list();

        // Single-query SQL aggregation for Admin summary
        AdminPaymentsResponse.Summary summary = jdbc.sql("""
                SELECT
                    COUNT(*) FILTER (WHERE status = 'paid') AS paid_count,
                    COALESCE(SUM(amount) FILTER (WHERE status = 'paid'), 0) AS gross,
                    COUNT(*) FILTER (WHERE status = 'pending' AND created_at >= ?) AS pending_count,
                    COUNT(*) FILTER (WHERE status = 'failed') AS failed_count
                FROM orders
                """)
                .param(cutoff)
                .query((rs, rowNum) -> {
                    long paidCount = rs.getLong("paid_count");
                    long gross = rs.getLong("gross");
                    long pendingCount = rs.getLong("pending_count");
                    long failedCount = rs.getLong("failed_count");
                    return new AdminPaymentsResponse.Summary(
                            paidCount, gross, gross * PLATFORM_FEE_PERCENT / 100, pendingCount, failedCount);
                }).single();

        return new AdminPaymentsResponse(toDtos(rows), total == null ? 0L : total, p.page(), p.size(), summary, providers());
    }

    private String toJsonSafe(Object obj) {
        try {
            return mapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
