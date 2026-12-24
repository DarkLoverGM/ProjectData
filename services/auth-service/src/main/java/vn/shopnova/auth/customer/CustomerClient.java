package vn.shopnova.auth.customer;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import vn.shopnova.common.internal.InternalClient;

/**
 * Lấy hồ sơ khách hàng (bảng {@code customer} thuộc customer-service) để lồng vào {@code user.customer}
 * như relation của NestJS. Chỉ dùng khi ĐỌC: customer-service lỗi → trả null, response vẫn trả về.
 */
@Component
public class CustomerClient {

  private static final Logger log = LoggerFactory.getLogger(CustomerClient.class);
  private static final String SERVICE = "customer-service";
  private static final ParameterizedTypeReference<Map<String, Object>> ONE =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Map<String, Object>>> MANY =
      new ParameterizedTypeReference<>() {};

  private final InternalClient internal;

  public CustomerClient(InternalClient internal) {
    this.internal = internal;
  }

  /** {@code GET /internal/customers/by-user/{userId}} (customer-service tự tạo nếu chưa có). */
  public Map<String, Object> byUser(UUID userId) {
    try {
      return internal.service(SERVICE).get("/internal/customers/by-user/{id}", ONE, userId);
    } catch (RuntimeException e) {
      log.warn("Không lấy được customer của user {}: {}", userId, e.getMessage());
      return null;
    }
  }

  /** {@code POST /internal/customers/by-users} — 1 lời gọi cho cả trang; key = userId. */
  public Map<String, Map<String, Object>> byUsers(Collection<UUID> userIds) {
    Map<String, Map<String, Object>> out = new HashMap<>();
    if (userIds.isEmpty()) return out;
    try {
      List<Map<String, Object>> res =
          internal
              .service(SERVICE)
              .post("/internal/customers/by-users", Map.of("userIds", userIds), MANY);
      if (res != null) {
        for (Map<String, Object> c : res) {
          Object uid = c.get("userId");
          if (uid != null) out.putIfAbsent(uid.toString(), c);
        }
      }
    } catch (RuntimeException e) {
      log.warn("Không lấy được danh sách customer: {}", e.getMessage());
    }
    return out;
  }
}
