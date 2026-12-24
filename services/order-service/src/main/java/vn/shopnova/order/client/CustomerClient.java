package vn.shopnova.order.client;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của customer-service mà order-service dùng (docs/CONTRACTS.md §3). */
@Component
public class CustomerClient {

  public static final String SERVICE = "customer-service";

  private final InternalClient internal;

  public CustomerClient(InternalClient internal) {
    this.internal = internal;
  }

  /** CustomerDto của user, customer-service tự tạo nếu chưa có. */
  public JsonNode getOrCreateCustomer(UUID userId) {
    return internal.service(SERVICE).get("/internal/customers/by-user/{userId}", JsonNode.class, userId);
  }

  /** CustomerDto[] theo lô (id không tồn tại bị bỏ qua). */
  public List<JsonNode> customersByIds(Collection<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    List<JsonNode> list = internal.service(SERVICE).post(
        "/internal/customers/batch", Map.of("ids", ids), new ParameterizedTypeReference<List<JsonNode>>() {});
    return list == null ? List.of() : list;
  }

  public long countCustomers() {
    JsonNode res = internal.service(SERVICE).get("/internal/customers/count", JsonNode.class);
    return res == null ? 0 : res.path("count").asLong(0);
  }
}
