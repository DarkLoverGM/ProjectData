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

/** API nội bộ của shop-service: {@code GET /internal/shops/{id}}, {@code POST /internal/shops/batch}. */
@Component
public class ShopClient {

  public static final String SERVICE = "shop-service";

  private final InternalClient internal;

  public ShopClient(InternalClient internal) {
    this.internal = internal;
  }

  public Optional<JsonNode> shop(UUID id) {
    try {
      return Optional.ofNullable(internal.service(SERVICE).get("/internal/shops/{id}", JsonNode.class, id));
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return Optional.empty();
      throw e;
    }
  }

  /** Nhiều shop trong 1 lời gọi lô. */
  public Map<UUID, JsonNode> shopsByIds(Collection<UUID> ids) {
    return BatchLookup.byIds(internal, SERVICE, "/internal/shops/batch", ids);
  }
}
