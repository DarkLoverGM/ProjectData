package vn.shopnova.product.ref;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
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
 * Dữ liệu tham chiếu do service khác sở hữu: danh mục (category-service), thương hiệu (brand-service),
 * gian hàng (shop-service).
 *
 * <ul>
 *   <li><b>Đọc kèm cache</b> ({@link #categories}, {@link #brands}, {@link #shops}): mỗi id tra cache Redis
 *       ({@code shopnova:cache:categorySummary::<id>}...), các id còn thiếu lấy bằng <b>1 lời gọi batch</b> rồi
 *       ghi vào cache (TTL 10 phút). Cache bị xóa theo sự kiện {@code category.changed} / {@code brand.changed}
 *       / {@code shop.changed}. Dùng {@link CacheManager} trực tiếp thay vì {@code @Cacheable} vì {@code @Cacheable}
 *       chỉ cache theo cả tham số (cả danh sách id), không cache được từng phần tử của một lời gọi batch.
 *   <li><b>Đọc tươi</b> ({@link #categoryFresh}, {@link #brandFresh}, {@link #shopByOwner}): bỏ qua cache, dùng cho
 *       kiểm tra khi GHI (service đích lỗi → 503 lan ra, không ghi).
 * </ul>
 */
@Component
public class RefDataClient {

  public static final String CATEGORY_CACHE = "categorySummary";
  public static final String BRAND_CACHE = "brandSummary";
  public static final String SHOP_CACHE = "shopSummary";

  private static final Logger log = LoggerFactory.getLogger(RefDataClient.class);

  private static final ParameterizedTypeReference<List<CategorySummary>> CATEGORY_LIST = new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<BrandSummary>> BRAND_LIST = new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<ShopSummary>> SHOP_LIST = new ParameterizedTypeReference<>() {};

  private final InternalClient internal;
  private final CacheManager cacheManager;

  public RefDataClient(InternalClient internal, CacheManager cacheManager) {
    this.internal = internal;
    this.cacheManager = cacheManager;
  }

  // ------------------------------------------------------------------ đọc kèm cache

  /** Danh mục theo id (kể cả đã xóa mềm). Service đích lỗi → ApiException 503. */
  public Map<UUID, CategorySummary> categories(Collection<UUID> ids) {
    return cachedBatch(CATEGORY_CACHE, CategorySummary.class, ids, missing ->
        internal.service("category-service").post("/internal/categories/batch", Map.of("ids", missing), CATEGORY_LIST),
        CategorySummary::id);
  }

  public Map<UUID, BrandSummary> brands(Collection<UUID> ids) {
    return cachedBatch(BRAND_CACHE, BrandSummary.class, ids, missing ->
        internal.service("brand-service").post("/internal/brands/batch", Map.of("ids", missing), BRAND_LIST),
        BrandSummary::id);
  }

  public Map<UUID, ShopSummary> shops(Collection<UUID> ids) {
    return cachedBatch(SHOP_CACHE, ShopSummary.class, ids, missing ->
        internal.service("shop-service").post("/internal/shops/batch", Map.of("ids", missing), SHOP_LIST),
        ShopSummary::id);
  }

  /** Như các hàm trên nhưng khi service đích lỗi chỉ ghi log và trả map rỗng (quan hệ lồng → null). */
  public <T> Map<UUID, T> orEmpty(String what, java.util.function.Supplier<Map<UUID, T>> call) {
    try {
      return call.get();
    } catch (ApiException e) {
      log.warn("Không lấy được {}: {} — bỏ trống quan hệ lồng", what, e.getMessage());
      return Map.of();
    }
  }

  // ------------------------------------------------------------------ đọc tươi (đường GHI)

  /** Danh mục (kể cả đã xóa mềm) hoặc null nếu không tồn tại. Lỗi → 503. */
  public CategorySummary categoryFresh(UUID id) {
    List<CategorySummary> list =
        internal.service("category-service").post("/internal/categories/batch", Map.of("ids", List.of(id)), CATEGORY_LIST);
    return list == null ? null : list.stream().filter(c -> id.equals(c.id())).findFirst().orElse(null);
  }

  /** Thương hiệu (kể cả đã xóa mềm) hoặc null nếu không tồn tại. Lỗi → 503. */
  public BrandSummary brandFresh(UUID id) {
    List<BrandSummary> list =
        internal.service("brand-service").post("/internal/brands/batch", Map.of("ids", List.of(id)), BRAND_LIST);
    return list == null ? null : list.stream().filter(b -> id.equals(b.id())).findFirst().orElse(null);
  }

  /** Gian hàng của user hoặc null (404). Lỗi khác → lan ra (503). */
  public ShopSummary shopByOwner(UUID ownerId) {
    try {
      return internal.service("shop-service").get("/internal/shops/by-owner/{ownerId}", ShopSummary.class, ownerId);
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
  }

  // ------------------------------------------------------------------ xóa cache (theo sự kiện)

  public void evictCategory(UUID id) {
    evict(CATEGORY_CACHE, id);
  }

  public void evictBrand(UUID id) {
    evict(BRAND_CACHE, id);
  }

  public void evictShop(UUID id) {
    evict(SHOP_CACHE, id);
  }

  private void evict(String cacheName, UUID id) {
    Cache cache = cacheManager.getCache(cacheName);
    if (cache != null && id != null) cache.evict(id.toString());
  }

  // ------------------------------------------------------------------ cache theo từng id + 1 batch cho phần thiếu

  private <T> Map<UUID, T> cachedBatch(
      String cacheName,
      Class<T> type,
      Collection<UUID> ids,
      Function<List<UUID>, List<T>> fetch,
      Function<T, UUID> idOf) {
    Set<UUID> wanted = new LinkedHashSet<>();
    ids.stream().filter(Objects::nonNull).forEach(wanted::add);
    Map<UUID, T> out = new LinkedHashMap<>();
    if (wanted.isEmpty()) return out;
    Cache cache = cacheManager.getCache(cacheName);
    List<UUID> missing = new ArrayList<>();
    for (UUID id : wanted) {
      T hit = null;
      if (cache != null) {
        try {
          hit = cache.get(id.toString(), type);
        } catch (RuntimeException e) {
          // Redis lỗi hoặc giá trị không đọc được → coi như chưa có trong cache
          log.debug("Cache {} lỗi với {}: {}", cacheName, id, e.getMessage());
        }
      }
      if (hit != null) out.put(id, hit); else missing.add(id);
    }
    if (missing.isEmpty()) return out;
    List<T> fetched = fetch.apply(missing);
    if (fetched != null) {
      for (T item : fetched) {
        UUID id = idOf.apply(item);
        out.put(id, item);
        if (cache != null) {
          try {
            cache.put(id.toString(), item);
          } catch (RuntimeException e) {
            log.debug("Không ghi được cache {} cho {}: {}", cacheName, id, e.getMessage());
          }
        }
      }
    }
    return out;
  }
}
