package vn.shopnova.review.client;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/**
 * Lấy thông tin người dùng từ auth-service ({@code POST /internal/users/batch}) để gắn
 * {@code comment.user} / {@code shop.owner}. Mất kết nối thì trả map rỗng (quan hệ bị bỏ khỏi JSON,
 * giống NestJS khi quan hệ không có) để trang sản phẩm / gian hàng vẫn đọc được.
 */
@Component
public class AuthClient {

  private static final Logger log = LoggerFactory.getLogger(AuthClient.class);
  private static final ParameterizedTypeReference<List<Map<String, Object>>> USERS =
      new ParameterizedTypeReference<>() {};

  private final InternalClient internal;

  public AuthClient(InternalClient internal) {
    this.internal = internal;
  }

  /** userId → UserDto (đủ trường, như relation {@code owner} của TypeORM). */
  public Map<UUID, Map<String, Object>> usersByIds(Collection<UUID> ids) {
    List<String> distinct =
        ids.stream().filter(Objects::nonNull).map(UUID::toString).distinct().toList();
    if (distinct.isEmpty()) return Map.of();
    try {
      List<Map<String, Object>> users =
          internal.service("auth-service").post("/internal/users/batch", Map.of("ids", distinct), USERS);
      if (users == null) return Map.of();
      return users.stream()
          .filter(u -> u.get("id") != null)
          .collect(
              Collectors.toMap(
                  u -> UUID.fromString(u.get("id").toString()), u -> u, (a, b) -> a, LinkedHashMap::new));
    } catch (ApiException e) {
      log.warn("Không lấy được thông tin người dùng từ auth-service: {}", e.getMessage());
      return Map.of();
    }
  }

  /** {@code toPublicUser}: bỏ email (trừ khi includeEmail), firebaseUid, passwordHash. */
  public static Map<String, Object> toPublicUser(Map<String, Object> user, boolean includeEmail) {
    if (user == null) return null;
    Map<String, Object> copy = new LinkedHashMap<>(user);
    copy.remove("firebaseUid");
    copy.remove("passwordHash");
    if (!includeEmail) copy.remove("email");
    return copy;
  }
}
