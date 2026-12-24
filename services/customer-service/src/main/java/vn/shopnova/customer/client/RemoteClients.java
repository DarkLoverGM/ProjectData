package vn.shopnova.customer.client;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import vn.shopnova.common.internal.InternalClient;

/**
 * Gọi API nội bộ của auth-service và order-service (docs/CONTRACTS.md §3). Lỗi được ném lên
 * ({@code ApiException} 4xx / 503); nơi gọi quyết định bỏ trống field (khi đọc) hay báo lỗi (khi ghi).
 */
@Component
public class RemoteClients {

  private static final ParameterizedTypeReference<Map<String, Object>> ONE =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Map<String, Object>>> MANY =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Object>> ORDERS =
      new ParameterizedTypeReference<>() {};

  private final InternalClient internal;

  public RemoteClients(InternalClient internal) {
    this.internal = internal;
  }

  /** auth-service {@code GET /internal/users/{id}} → UserDto (404 nếu không có). */
  public Map<String, Object> user(UUID userId) {
    return internal.service("auth-service").get("/internal/users/{id}", ONE, userId);
  }

  /** auth-service {@code POST /internal/users/batch} → UserDto[]. */
  public List<Map<String, Object>> users(Collection<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    List<Map<String, Object>> res =
        internal.service("auth-service").post("/internal/users/batch", Map.of("ids", ids), MANY);
    return res == null ? List.of() : res;
  }

  /** order-service {@code GET /internal/orders/by-customer/{id}} — mới nhất trước. */
  public List<Object> ordersByCustomer(UUID customerId) {
    List<Object> res =
        internal.service("order-service").get("/internal/orders/by-customer/{id}", ORDERS, customerId);
    return res == null ? List.of() : res;
  }
}
