package vn.shopnova.complaint.client;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của auth-service: {@code POST /internal/users/batch} → {@code UserDto[]}. */
@Component
public class AuthClient {

  public static final String SERVICE = "auth-service";

  private final InternalClient internal;

  public AuthClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Lấy nhiều user trong 1 lần gọi; id không tồn tại bị bỏ qua. */
  public Map<UUID, JsonNode> usersByIds(Collection<UUID> ids) {
    Set<UUID> keys = Lookups.distinct(ids);
    Map<UUID, JsonNode> out = new HashMap<>();
    if (keys.isEmpty()) return out;
    List<JsonNode> list =
        internal
            .service(SERVICE)
            .post("/internal/users/batch", Map.of("ids", keys), new ParameterizedTypeReference<List<JsonNode>>() {});
    if (list != null) {
      for (JsonNode u : list) {
        String id = u.path("id").asString(null);
        if (id != null) out.put(UUID.fromString(id), u);
      }
    }
    return out;
  }
}
