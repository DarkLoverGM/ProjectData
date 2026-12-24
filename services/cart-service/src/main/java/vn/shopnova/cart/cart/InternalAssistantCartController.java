package vn.shopnova.cart.cart;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API nội bộ cho assistant-service (CONTRACTS.md §3 — cart / assistant). */
@RestController
@RequestMapping("/internal/assistant/cart")
public class InternalAssistantCartController {

  private final CartService cart;

  public InternalAssistantCartController(CartService cart) {
    this.cart = cart;
  }

  /**
   * Giỏ hàng đã hydrate của user, y như {@code GET /api/customers/me/cart} —
   * {@code get_my_cart}, {@code estimate_checkout} (useMyCart), {@code propose_action} apply_coupon.
   */
  @GetMapping("/{userId}")
  public List<CartLine> cart(@PathVariable UUID userId) {
    return cart.getCart(userId);
  }
}
