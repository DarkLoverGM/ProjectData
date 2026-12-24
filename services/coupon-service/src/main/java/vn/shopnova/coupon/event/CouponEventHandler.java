package vn.shopnova.coupon.event;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.coupon.client.ShopClient;
import vn.shopnova.coupon.redemption.RedemptionService;
import vn.shopnova.coupon.redemption.RedemptionService.OrderRef;

/**
 * Sự kiện coupon-service nghe (docs/CONTRACTS.md §4):
 * <ul>
 *   <li>{@code order.placed}: redemption → confirmed + orderId/orderCode/orderCreatedAt.</li>
 *   <li>{@code order.cancelled}: đơn bị hủy đang giữ mã → redemption released, usedCount−−.</li>
 *   <li>{@code shop.changed}: xóa cache shop (coupon.shop).</li>
 * </ul>
 */
@Component
public class CouponEventHandler implements DomainEventHandler {

  private final RedemptionService redemptions;
  private final ShopClient shops;

  public CouponEventHandler(RedemptionService redemptions, ShopClient shops) {
    this.redemptions = redemptions;
    this.shops = shops;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of("order.placed", "order.cancelled", "shop.changed");
  }

  @Override
  public void handle(DomainEvent event) {
    JsonNode p = event.payload();
    switch (event.type()) {
      case "order.placed" -> redemptions.onOrderPlaced(
          uuid(p, "reservationId"), uuid(p, "couponId"), uuid(p, "userId"), couponOrder(p));
      case "order.cancelled" -> redemptions.onOrderCancelled(
          uuid(p, "reservationId"), uuid(p, "orderId"), uuid(p, "couponId"));
      case "shop.changed" -> {
        UUID shopId = uuid(p, "shopId");
        if (shopId != null) shops.evict(shopId);
      }
      default -> { }
    }
  }

  /** Đơn tách mang mã (orders[].couponId ≠ null); thiếu thì lấy đơn đầu tiên. */
  static OrderRef couponOrder(JsonNode p) {
    JsonNode list = p.path("orders");
    if (!list.isArray() || list.isEmpty()) return null;
    JsonNode chosen = null;
    for (JsonNode o : list) {
      if (uuid(o, "couponId") != null) {
        chosen = o;
        break;
      }
    }
    if (chosen == null) chosen = list.get(0);
    return new OrderRef(uuid(chosen, "id"), text(chosen, "orderCode"), instant(chosen.path("createdAt")));
  }

  static UUID uuid(JsonNode node, String field) {
    String s = text(node, field);
    return s == null || s.isEmpty() ? null : UUID.fromString(s);
  }

  static String text(JsonNode node, String field) {
    JsonNode v = node.path(field);
    return v.isNull() || v.isMissingNode() ? null : v.asString();
  }

  /** ISO-8601 hoặc epoch (giây có phần thập phân / mili-giây) tùy cách Jackson ghi Instant. */
  static Instant instant(JsonNode v) {
    if (v == null || v.isNull() || v.isMissingNode()) return null;
    if (v.isNumber()) {
      if (v.isIntegralNumber() && Math.abs(v.asLong()) > 100_000_000_000L) return Instant.ofEpochMilli(v.asLong());
      double sec = v.asDouble();
      long whole = (long) Math.floor(sec);
      return Instant.ofEpochSecond(whole, Math.round((sec - whole) * 1_000_000_000L));
    }
    return Instant.parse(v.asString());
  }
}
