package vn.shopnova.chat.client;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của auth-service (docs/CONTRACTS.md §3). Trả {@code UserDto} dạng JsonNode. */
@Component
public class AuthClient {

  public static final String SERVICE = "auth-service";

  private final InternalClient internal;

  public AuthClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Lấy nhiều user trong 1 lần gọi; id không tồn tại bị bỏ qua. */
  public Map<UUID, JsonNode> usersByIds(Collection<UUID> ids) {
    return BatchLookup.byIds(internal, SERVICE, "/internal/users/batch", ids);
  }

  /** Admin tạo sớm nhất (người nhận chat cho sản phẩm của Sàn). */
  public Optional<JsonNode> firstAdmin() {
    try {
      return Optional.ofNullable(internal.service(SERVICE).get("/internal/users/first-admin", JsonNode.class));
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return Optional.empty();
      throw e;
    }
  }
}
