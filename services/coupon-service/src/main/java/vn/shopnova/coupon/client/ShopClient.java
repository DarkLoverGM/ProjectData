package vn.shopnova.coupon.client;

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
 * {@code coupon.shop} của voucher shop: lấy theo lô từ shop-service ({@code POST /internal/shops/batch}),
 * cache Redis {@code shopnova:cache:couponShop::<shopId>} (giá trị là chuỗi JSON ShopDto, TTL 10 phút),
 * xóa khi nhận sự kiện {@code shop.changed}. Chỉ dùng khi ĐỌC: shop-service lỗi → shop = null.
 */
@Component
public class ShopClient {

  private static final Logger log = LoggerFactory.getLogger(ShopClient.class);

  public static final String SERVICE = "shop-service";
  /** Tên riêng của coupon-service (product-service cũng cache shop nhưng với kiểu dữ liệu khác). */
  public static final String CACHE = "couponShop";

  private final InternalClient internal;
  private final CacheManager cacheManager;
  /**
   * Đọc JSON giữ nguyên số thập phân (10.00 không thành 10.0) để field lồng giống hệt JSON của service sở hữu.
   */
  private final ObjectMapper mapper = JsonMapper.builder()
      .enable(JsonNodeFeature.USE_BIG_DECIMAL_FOR_FLOATS)
      .disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
      .build();

  public ShopClient(InternalClient internal, CacheManager cacheManager) {
    this.internal = internal;
    this.cacheManager = cacheManager;
  }

  /** shopId → ShopDto (thiếu key = không lấy được / không tồn tại). Tối đa 1 lời gọi mạng. */
  public Map<UUID, JsonNode> findShops(Collection<UUID> ids) {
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
      String raw = internal.service(SERVICE).post("/internal/shops/batch", Map.of("ids", missing), String.class);
      JsonNode list = raw == null ? null : mapper.readTree(raw);
      if (list != null && list.isArray()) {
        for (JsonNode shop : list) {
          String id = shop.path("id").asString(null);
          if (id == null) continue;
          UUID uid = UUID.fromString(id);
          out.put(uid, shop);
          writeCache(cache, uid, shop);
        }
      }
    } catch (RuntimeException e) {
      log.warn("Không lấy được shop từ shop-service: {}", e.getMessage());
    }
    return out;
  }

  public void evict(UUID shopId) {
    Cache cache = cache();
    if (cache == null) return;
    try {
      cache.evict(shopId.toString());
    } catch (RuntimeException e) {
      log.warn("Không xóa được cache shop {}: {}", shopId, e.getMessage());
    }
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
      return null; // Redis lỗi / dữ liệu hỏng → coi như chưa cache
    }
  }

  private void writeCache(Cache cache, UUID id, JsonNode shop) {
    if (cache == null) return;
    try {
      cache.put(id.toString(), mapper.writeValueAsString(shop));
    } catch (RuntimeException e) {
      log.debug("Không ghi được cache shop {}: {}", id, e.getMessage());
    }
  }
}
