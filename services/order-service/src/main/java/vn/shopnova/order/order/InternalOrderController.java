package vn.shopnova.order.order;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API nội bộ của order-service (docs/CONTRACTS.md §3), bảo vệ bằng header X-Internal-Token. */
@RestController
@RequestMapping("/internal/orders")
public class InternalOrderController {

  private final OrderService orders;

  public InternalOrderController(OrderService orders) {
    this.orders = orders;
  }

  /** Có đơn delivered của user chứa sản phẩm (comment Verified Purchase). */
  @GetMapping("/purchased")
  public Map<String, Object> purchased(@RequestParam UUID userId, @RequestParam UUID productId) {
    return Map.of("purchased", orders.purchased(userId, productId));
  }

  /** Đơn của khách hàng, mới nhất trước (GET /api/customers/:id kèm orders). */
  @GetMapping("/by-customer/{customerId}")
  public List<OrderView> byCustomer(@PathVariable UUID customerId) {
    return orders.byCustomer(customerId);
  }

  /** Đơn kèm orderDetails (+ coupon) — complaint.order. */
  @GetMapping("/{id}")
  public OrderView get(@PathVariable UUID id) {
    return orders.getInternal(id);
  }
}
