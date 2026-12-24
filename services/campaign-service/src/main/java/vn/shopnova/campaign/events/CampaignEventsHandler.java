package vn.shopnova.campaign.events;

import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.campaign.CampaignProductRepository;
import vn.shopnova.campaign.client.ShopClient;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;

/**
 * Sự kiện campaign-service nghe (CONTRACTS.md §4):
 *
 * <ul>
 *   <li>{@code product.deleted}: đăng ký pending/approved của sản phẩm → rejected (trả lại slot)
 *   <li>{@code product.purged}: xóa các đăng ký của sản phẩm
 *   <li>{@code shop.changed}: xóa cache {@code shopSummary} của shop đó
 * </ul>
 * Các thao tác đều idempotent (chạy lại không đổi kết quả).
 */
@Component
public class CampaignEventsHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(CampaignEventsHandler.class);

  public static final String PRODUCT_DELETED = "product.deleted";
  public static final String PRODUCT_PURGED = "product.purged";
  public static final String SHOP_CHANGED = "shop.changed";

  private final CampaignProductRepository registrations;
  private final ShopClient shops;

  public CampaignEventsHandler(CampaignProductRepository registrations, ShopClient shops) {
    this.registrations = registrations;
    this.shops = shops;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(PRODUCT_DELETED, PRODUCT_PURGED, SHOP_CHANGED);
  }

  @Override
  public void handle(DomainEvent event) {
    JsonNode p = event.payload();
    switch (event.type()) {
      case PRODUCT_DELETED -> {
        UUID productId = uuid(p, "productId");
        if (productId == null) return;
        int n = registrations.rejectActiveForProduct(productId);
        if (n > 0) log.info("product.deleted {}: {} đăng ký sự kiện → rejected", productId, n);
      }
      case PRODUCT_PURGED -> {
        UUID productId = uuid(p, "productId");
        if (productId != null) registrations.deleteByProduct(productId);
      }
      case SHOP_CHANGED -> shops.evict(uuid(p, "shopId"));
      default -> { }
    }
  }

  static UUID uuid(JsonNode node, String field) {
    JsonNode v = node.path(field);
    if (v.isMissingNode() || v.isNull() || v.asString().isBlank()) return null;
    return UUID.fromString(v.asString());
  }
}
