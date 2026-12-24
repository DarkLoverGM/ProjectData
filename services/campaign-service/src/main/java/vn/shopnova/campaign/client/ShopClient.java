package vn.shopnova.campaign.client;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/**
 * Gọi shop-service. Dữ liệu shop (đọc nhiều, ít đổi) được cache Redis theo từng id trong cache
 * {@value #CACHE} (TTL chung 10 phút); thiếu id nào thì lấy bằng MỘT lời gọi {@code POST /internal/shops/batch}.
 * Cache bị xóa khi nhận sự kiện {@code shop.changed} ({@link #evict}).
 */
@Component
public class ShopClient {

  public static final String CACHE = "shopSummary";
  private static final Logger log = LoggerFactory.getLogger(ShopClient.class);
  private static final ParameterizedTypeReference<List<ShopDto>> LIST = new ParameterizedTypeReference<>() {};

  private final InternalClient internal;
  private final CacheManager cacheManager;

  public ShopClient(InternalClient internal, CacheManager cacheManager) {
    this.internal = internal;
    this.cacheManager = cacheManager;
  }

  /** Shop của chủ shop (không cache — dùng để kiểm tra khi ghi). 404 → null, lỗi khác ném tiếp (503). */
  public ShopDto byOwner(UUID ownerId) {
    try {
      return internal.service("shop-service").get("/internal/shops/by-owner/{id}", ShopDto.class, ownerId);
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
  }

  /** id → shop cho phần dữ liệu lồng. shop-service lỗi → các shop chưa có trong cache bị bỏ (null). */
  public Map<UUID, ShopDto> byIds(Collection<UUID> ids) {
    List<UUID> distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
    Map<UUID, ShopDto> out = new LinkedHashMap<>();
    if (distinct.isEmpty()) return out;
    Cache cache = cache();
    List<UUID> missing = new java.util.ArrayList<>();
    for (UUID id : distinct) {
      ShopDto hit = null;
      if (cache != null) {
        try {
          hit = cache.get(id.toString(), ShopDto.class);
        } catch (RuntimeException e) {
          log.debug("Đọc cache shop lỗi: {}", e.getMessage());
        }
      }
      if (hit != null) out.put(id, hit);
      else missing.add(id);
    }
    if (missing.isEmpty()) return out;
    List<ShopDto> fetched;
    try {
      fetched = internal.service("shop-service").post("/internal/shops/batch", Map.of("ids", missing), LIST);
    } catch (ApiException e) {
      log.warn("Không lấy được thông tin gian hàng từ shop-service: {}", e.getMessage());
      return out;
    }
    if (fetched == null) return out;
    for (ShopDto s : fetched) {
      if (s == null || s.id() == null) continue;
      out.put(s.id(), s);
      if (cache != null) {
        try {
          cache.put(s.id().toString(), s);
        } catch (RuntimeException e) {
          log.debug("Ghi cache shop lỗi: {}", e.getMessage());
        }
      }
    }
    return out;
  }

  public void evict(UUID shopId) {
    Cache cache = cache();
    if (cache != null && shopId != null) cache.evict(shopId.toString());
  }

  private Cache cache() {
    return cacheManager.getCache(CACHE);
  }
}
