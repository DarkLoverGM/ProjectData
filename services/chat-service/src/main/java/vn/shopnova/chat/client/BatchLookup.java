package vn.shopnova.chat.client;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.internal.InternalClient;

/** Gọi 1 endpoint lô {@code POST <path> {ids}} → map id → bản ghi (id không tồn tại bị bỏ qua). */
final class BatchLookup {
  private static final ParameterizedTypeReference<List<JsonNode>> LIST = new ParameterizedTypeReference<>() {};

  private BatchLookup() {}

  static Map<UUID, JsonNode> byIds(InternalClient internal, String service, String path, Collection<UUID> ids) {
    Set<UUID> keys = Lookups.distinct(ids);
    Map<UUID, JsonNode> out = new HashMap<>();
    if (keys.isEmpty()) return out;
    List<JsonNode> list = internal.service(service).post(path, Map.of("ids", keys), LIST);
    if (list != null) {
      for (JsonNode n : list) {
        String id = n.path("id").asString(null);
        if (id != null) out.put(UUID.fromString(id), n);
      }
    }
    return out;
  }
}
