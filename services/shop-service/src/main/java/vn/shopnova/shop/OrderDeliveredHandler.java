package vn.shopnova.shop;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;

/**
 * {@code order.delivered} {@code {orderId, userId, shopId, sellerPayout, productIds[]}}: cộng tiền vào ví
 * người bán ({@code availableBalance += sellerPayout}) rồi phát {@code shop.changed}. Consumer chạy handler
 * trong transaction và chống trùng theo event id nên không cộng hai lần.
 */
@Component
public class OrderDeliveredHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(OrderDeliveredHandler.class);
  public static final String ORDER_DELIVERED = "order.delivered";

  private final JdbcTemplate jdbc;
  private final ShopService shops;

  public OrderDeliveredHandler(JdbcTemplate jdbc, ShopService shops) {
    this.jdbc = jdbc;
    this.shops = shops;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(ORDER_DELIVERED);
  }

  @Override
  public void handle(DomainEvent event) {
    JsonNode p = event.payload();
    JsonNode shopNode = p.path("shopId");
    JsonNode payout = p.path("sellerPayout");
    if (shopNode.isMissingNode() || shopNode.isNull() || shopNode.asString().isBlank()) return;
    if (payout.isMissingNode() || payout.isNull()) return;
    UUID shopId = UUID.fromString(shopNode.asString());
    BigDecimal amount = new BigDecimal(payout.asString());
    int n =
        jdbc.update(
            "UPDATE shop SET \"availableBalance\" = \"availableBalance\" + ?, \"updatedAt\" = now() WHERE id = ?",
            amount, shopId);
    if (n == 0) {
      log.warn("order.delivered {}: không tìm thấy shop {}", event.id(), shopId);
      return;
    }
    shops.publishChanged(shopId);
  }
}
