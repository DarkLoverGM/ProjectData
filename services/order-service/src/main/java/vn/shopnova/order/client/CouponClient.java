package vn.shopnova.order.client;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.common.internal.InternalClient;

/**
 * API nội bộ của coupon-service (docs/CONTRACTS.md §3, §6): redeem/release trong saga đặt hàng và
 * {@code order.coupon} theo lô — cache Redis {@code shopnova:cache:couponSummary::<couponId>} (chuỗi JSON,
 * hết hạn theo TTL 10 phút).
 */
@Component
public class CouponClient {

  private static final Logger log = LoggerFactory.getLogger(CouponClient.class);

  public static final String SERVICE = "coupon-service";
  public static final String CACHE = "couponSummary";

  private final InternalClient internal;
  private final CacheManager cacheManager;
  /**
   * Đọc JSON giữ nguyên số thập phân (10.00 không thành 10.0) để field lồng giống hệt JSON của service sở hữu.
   */
  private final ObjectMapper mapper = JsonMapper.builder()
      .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
      .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
      .build();

  public CouponClient(InternalClient internal, CacheManager cacheManager) {
    this.internal = internal;
    this.cacheManager = cacheManager;
  }

  public record Redeemed(UUID couponId, String code, BigDecimal discountAmount) {}

  /** Saga bước 4: kiểm tra mã + giữ 1 lượt dùng (idempotent theo reservationId). Lỗi kiểm tra → 400 nguyên văn. */
  public Redeemed redeem(UUID reservationId, String code, BigDecimal orderAmount, UUID userId) {
    Map<String, Object> body = new java.util.LinkedHashMap<>();
    body.put("reservationId", reservationId);
    body.put("code", code);
    body.put("orderAmount", orderAmount);
    body.put("userId", userId);
    return internal.service(SERVICE).post("/internal/coupons/redeem", body, Redeemed.class);
  }

  /** Bù trừ saga: trả lượt dùng mã (idempotent). */
  public void release(UUID reservationId) {
    internal.service(SERVICE).post("/internal/coupons/release", Map.of("reservationId", reservationId), JsonNode.class);
  }

  /**
   * CouponDto theo id (kể cả đã xóa mềm) — 1 lời gọi batch cho các id chưa có trong cache.
   * coupon-service lỗi → các id đó thiếu trong kết quả (order.coupon = null).
   */
  public Map<UUID, JsonNode> findCoupons(Collection<UUID> ids) {
    Map<UUID, JsonNode> out = new HashMap<>();
    if (ids.isEmpty()) return out;
    Cache cache = cache();
    Set<UUID> missing = new LinkedHashSet<>();
    for (UUID id : ids) {
      JsonNode cached = readCache(cache, id);
      if (cached != null) out.put(id, cached);
      else missing.add(id);
    }
    if (missing.isEmpty()) return out;
    try {
      String raw = internal.service(SERVICE).post("/internal/coupons/batch", Map.of("ids", missing), String.class);
      JsonNode list = raw == null ? null : mapper.readTree(raw);
      if (list != null && list.isArray()) {
        for (JsonNode c : list) {
          String id = c.path("id").asString(null);
          if (id == null) continue;
          UUID uid = UUID.fromString(id);
          out.put(uid, c);
          writeCache(cache, uid, c);
        }
      }
    } catch (RuntimeException e) {
      log.warn("Không lấy được mã giảm giá từ coupon-service: {}", e.getMessage());
    }
    return out;
  }

  private Cache cache() {
    try {
      return cacheManager.getCache(CACHE);
    } catch (RuntimeException e) {
      return null;
    }
  }

  private JsonNode readCache(Cache cache, UUID id) {
    if (cache == null) return null;
    try {
      String json = cache.get(id.toString(), String.class);
      return json == null ? null : mapper.readTree(json);
    } catch (RuntimeException e) {
      return null;
    }
  }

  private void writeCache(Cache cache, UUID id, JsonNode value) {
    if (cache == null) return;
    try {
      cache.put(id.toString(), mapper.writeValueAsString(value));
    } catch (RuntimeException e) {
      log.debug("Không ghi được cache coupon {}: {}", id, e.getMessage());
    }
  }
}
