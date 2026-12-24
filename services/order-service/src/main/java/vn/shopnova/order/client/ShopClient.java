package vn.shopnova.order.client;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của shop-service mà order-service dùng (đơn của seller). */
@Component
public class ShopClient {

  public static final String SERVICE = "shop-service";

  private final InternalClient internal;

  public ShopClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Shop của chủ shop, null nếu chưa có (404). */
  public JsonNode findShopByOwner(UUID ownerId) {
    try {
      return internal.service(SERVICE).get("/internal/shops/by-owner/{ownerId}", JsonNode.class, ownerId);
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
  }
}
