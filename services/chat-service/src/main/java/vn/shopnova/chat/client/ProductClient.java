package vn.shopnova.chat.client;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của product-service: {@code POST /internal/products/lookup} → {@code ProductSnapshot[]}. */
@Component
public class ProductClient {

  public static final String SERVICE = "product-service";

  private final InternalClient internal;

  public ProductClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Sản phẩm chưa xóa mềm theo lô (1 lời gọi). */
  public Map<UUID, JsonNode> productsByIds(Collection<UUID> ids) {
    return BatchLookup.byIds(internal, SERVICE, "/internal/products/lookup", ids);
  }
}
