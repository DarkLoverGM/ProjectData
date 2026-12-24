package vn.shopnova.order.order;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.order.client.CouponClient;
import vn.shopnova.order.client.CustomerClient;

/**
 * Ghép OrderEntity thành JSON đầy đủ: order_detail nạp theo lô từ DB; coupon (kể cả đã xóa mềm) theo lô từ
 * coupon-service ({@code POST /internal/coupons/batch}, có cache Redis); customer theo lô từ customer-service
 * ({@code POST /internal/customers/batch}) — tối đa 1 lời gọi mỗi service mỗi response, không bao giờ N+1.
 * Service kia lỗi → field lồng = null, đơn vẫn trả về.
 */
@Component
public class OrderAssembler {

  private static final Logger log = LoggerFactory.getLogger(OrderAssembler.class);

  /** Quan hệ cần nạp (giống relations: {...} bên TypeORM). */
  public record Rel(boolean customer, boolean coupon, boolean details) {
    public static final Rel ALL = new Rel(true, true, true);
    public static final Rel NONE = new Rel(false, false, false);
  }

  private final OrderDetailRepository details;
  private final CouponClient coupons;
  private final CustomerClient customers;

  public OrderAssembler(OrderDetailRepository details, CouponClient coupons, CustomerClient customers) {
    this.details = details;
    this.coupons = coupons;
    this.customers = customers;
  }

  public OrderView one(OrderEntity order, Rel rel) {
    return many(List.of(order), rel, Map.of()).get(0);
  }

  public List<OrderView> many(List<OrderEntity> orders, Rel rel) {
    return many(orders, rel, Map.of());
  }

  /**
   * @param knownCustomers customer đã có sẵn (vd vừa lấy trong saga đặt hàng) để khỏi gọi customer-service lại
   */
  public List<OrderView> many(List<OrderEntity> orders, Rel rel, Map<UUID, JsonNode> knownCustomers) {
    if (orders.isEmpty()) return List.of();
    List<UUID> ids = orders.stream().map(OrderEntity::getId).toList();

    Map<UUID, List<OrderDetail>> detailsByOrder = Map.of();
    if (rel.details()) {
      detailsByOrder = details.findByOrderIdInOrderByCreatedAtAsc(ids).stream()
          .collect(Collectors.groupingBy(OrderDetail::getOrderId));
    }

    Map<UUID, JsonNode> couponById = Map.of();
    if (rel.coupon()) {
      Set<UUID> couponIds = orders.stream().map(OrderEntity::getCouponId)
          .filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
      if (!couponIds.isEmpty()) couponById = coupons.findCoupons(couponIds);
    }

    Map<UUID, JsonNode> customerById = new HashMap<>(knownCustomers);
    if (rel.customer()) {
      Set<UUID> missing = new LinkedHashSet<>();
      for (OrderEntity o : orders) {
        if (o.getCustomerId() != null && !customerById.containsKey(o.getCustomerId())) {
          missing.add(o.getCustomerId());
        }
      }
      if (!missing.isEmpty()) {
        try {
          for (JsonNode c : customers.customersByIds(missing)) {
            String id = c.path("id").asString(null);
            if (id != null) customerById.put(UUID.fromString(id), c);
          }
        } catch (RuntimeException e) {
          // Đọc đơn vẫn chạy được khi customer-service tạm lỗi: customer = null
          log.warn("Không lấy được thông tin khách hàng từ customer-service: {}", e.getMessage());
        }
      }
    }

    List<OrderView> out = new ArrayList<>(orders.size());
    for (OrderEntity o : orders) {
      OrderView v = OrderView.of(o);
      if (rel.details()) v.orderDetails = detailsByOrder.getOrDefault(o.getId(), List.of());
      if (rel.coupon()) v.coupon = Optional.ofNullable(o.getCouponId() == null ? null : couponById.get(o.getCouponId()));
      if (rel.customer()) v.customer = Optional.ofNullable(customerById.get(o.getCustomerId()));
      out.add(v);
    }
    return out;
  }
}
