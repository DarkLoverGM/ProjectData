package vn.shopnova.product.events;

import static vn.shopnova.product.events.Payloads.uuid;

import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.product.stock.StockService;

/**
 * Sự kiện của order-service (CONTRACTS.md §4):
 *
 * <ul>
 *   <li>{@code order.placed}: reservation → confirmed
 *   <li>{@code order.cancelled}: trả kho (stock += q, soldCount -= q)
 * </ul>
 *
 * Consumer chạy handler trong transaction + chống trùng theo event id.
 */
@Component
public class OrderEventsHandler implements DomainEventHandler {

  public static final String ORDER_PLACED = "order.placed";
  public static final String ORDER_CANCELLED = "order.cancelled";

  private final StockService stock;
  private final JdbcTemplate jdbc;

  public OrderEventsHandler(StockService stock, JdbcTemplate jdbc) {
    this.stock = stock;
    this.jdbc = jdbc;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(ORDER_PLACED, ORDER_CANCELLED);
  }

  @Override
  public void handle(DomainEvent event) {
    JsonNode p = event.payload();
    switch (event.type()) {
      case ORDER_PLACED -> {
        UUID reservationId = uuid(p, "reservationId");
        if (reservationId != null) stock.confirm(reservationId);
      }
      case ORDER_CANCELLED -> {
        for (JsonNode it : p.path("items")) {
          UUID productId = uuid(it, "productId");
          int q = it.path("quantity").asInt(0);
          if (productId == null || q <= 0) continue;
          // Sản phẩm đã xóa vĩnh viễn thì UPDATE không ảnh hưởng dòng nào (bỏ qua)
          jdbc.update(
              "UPDATE products SET stock = stock + ?, \"soldCount\" = \"soldCount\" - ?, \"updatedAt\" = now() WHERE id = ?",
              q, q, productId);
        }
      }
      default -> { }
    }
  }
}
