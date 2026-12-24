package vn.shopnova.complaint.client;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của order-service: {@code GET /internal/orders/{id}}. */
@Component
public class OrderClient {

  private static final Logger log = LoggerFactory.getLogger(OrderClient.class);

  public static final String SERVICE = "order-service";

  private final InternalClient internal;

  public OrderClient(InternalClient internal) {
    this.internal = internal;
  }

  public Optional<JsonNode> order(UUID id) {
    try {
      return Optional.ofNullable(
          internal.service(SERVICE).get("/internal/orders/{id}", JsonNode.class, id));
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return Optional.empty();
      throw e;
    }
  }

  /**
   * Nhiều đơn (chỉ để ĐỌC, hiển thị {@code complaint.order}): order-service không có API lô nên gọi song
   * song theo id khác nhau (tối đa = số khiếu nại trong 1 trang). Đơn nào lỗi/không còn thì bỏ qua.
   */
  public Map<UUID, JsonNode> ordersByIdsSoft(Collection<UUID> ids) {
    return Lookups.parallel(
        ids,
        id -> {
          try {
            return order(id).orElse(null);
          } catch (ApiException e) {
            log.warn("Không lấy được đơn hàng {}: {}", id, e.getMessage());
            return null;
          }
        });
  }
}
