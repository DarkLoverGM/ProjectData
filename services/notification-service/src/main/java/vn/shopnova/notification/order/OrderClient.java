package vn.shopnova.notification.order;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.internal.InternalClient;

/** Giao tiếp đồng bộ (RestClient qua Eureka) tới API nội bộ của order-service. */
@Component
public class OrderClient {

  public static final String SERVICE = "order-service";

  private final InternalClient internal;

  public OrderClient(InternalClient internal) {
    this.internal = internal;
  }

  /** OrderView hiện tại; 404 → ApiException 404, mất kết nối/5xx → ApiException 503. */
  public JsonNode getOrder(UUID orderId) {
    return internal.service(SERVICE).get("/internal/orders/{id}", JsonNode.class, orderId);
  }
}
