package vn.shopnova.campaign.client;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/**
 * Gọi product-service: {@code GET /internal/products/{id}} (kiểm tra khi đăng ký) và
 * {@code POST /internal/products/lookup} (dữ liệu lồng {@code campaignProducts[].product}); cùng
 * {@code POST /internal/categories/batch}, {@code /internal/brands/batch} cho {@code product.category/brand}
 * của {@code GET /api/campaigns/active}. Kết quả là ProductSnapshot dạng Map (xem CONTRACTS.md §3).
 */
@Component
public class ProductClient {

  private static final Logger log = LoggerFactory.getLogger(ProductClient.class);
  private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST =
      new ParameterizedTypeReference<>() {};
  /** Trường chỉ có trong snapshot nội bộ, không thuộc JSON sản phẩm public. */
  static final List<String> SNAPSHOT_ONLY = List.of("shopOwnerId", "shopName", "shopSlug", "shopStatus");

  private final InternalClient internal;

  public ProductClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Snapshot sản phẩm chưa xóa mềm; không có → null; product-service lỗi → 503 (ném tiếp). */
  @SuppressWarnings("unchecked")
  public Map<String, Object> get(UUID productId) {
    try {
      return internal.service("product-service").get("/internal/products/{id}", Map.class, productId);
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
  }

  /** id → sản phẩm (đã bỏ trường shop* của snapshot). Lỗi → map rỗng (field lồng thành null). */
  public Map<UUID, Map<String, Object>> lookup(Collection<UUID> ids) {
    return byId(post("product-service", "/internal/products/lookup", ids), true);
  }

  /** id → category (đã xóa mềm coi như không có, giống join của TypeORM). */
  public Map<UUID, Map<String, Object>> categories(Collection<UUID> ids) {
    return byId(post("category-service", "/internal/categories/batch", ids), false);
  }

  public Map<UUID, Map<String, Object>> brands(Collection<UUID> ids) {
    return byId(post("brand-service", "/internal/brands/batch", ids), false);
  }

  private List<Map<String, Object>> post(String service, String uri, Collection<UUID> ids) {
    List<String> distinct = ids.stream().filter(Objects::nonNull).map(UUID::toString).distinct().toList();
    if (distinct.isEmpty()) return List.of();
    try {
      List<Map<String, Object>> list = internal.service(service).post(uri, Map.of("ids", distinct), LIST);
      return list == null ? List.of() : list;
    } catch (ApiException e) {
      log.warn("Không lấy được dữ liệu từ {} {}: {}", service, uri, e.getMessage());
      return List.of();
    }
  }

  static Map<UUID, Map<String, Object>> byId(List<Map<String, Object>> list, boolean product) {
    Map<UUID, Map<String, Object>> out = new LinkedHashMap<>();
    for (Map<String, Object> m : list) {
      if (m == null || m.get("id") == null) continue;
      if (!product && m.get("deletedAt") != null) continue;
      out.put(UUID.fromString(m.get("id").toString()), product ? toProduct(m) : m);
    }
    return out;
  }

  /** Snapshot → JSON sản phẩm lồng trong đăng ký sự kiện. */
  static Map<String, Object> toProduct(Map<String, Object> snapshot) {
    Map<String, Object> p = new LinkedHashMap<>(snapshot);
    SNAPSHOT_ONLY.forEach(p::remove);
    return p;
  }

  static UUID uuid(Object o) {
    return o == null ? null : UUID.fromString(o.toString());
  }
}
