package vn.shopnova.cart.cart;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.cart.cart.dto.CartRequests;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;

/** Giỏ hàng của người dùng đang đăng nhập — giữ nguyên route NestJS {@code /api/customers/me/cart/**}. */
@RestController
@RequestMapping("/api/customers/me/cart")
public class CartController {

  private final CartService cart;

  public CartController(CartService cart) {
    this.cart = cart;
  }

  private static UUID uid(AuthUser user) {
    return UUID.fromString(user.id());
  }

  /** productId đã qua kiểm tra định dạng UUID → dạng chuẩn chữ thường. */
  private static String norm(String productId) {
    return UUID.fromString(productId).toString();
  }

  private static List<CartItem> toItems(CartRequests.SyncCart dto) {
    return dto.items().stream().map(i -> new CartItem(norm(i.productId()), i.quantity())).toList();
  }

  @GetMapping
  public List<CartLine> getCart(@CurrentUser AuthUser user) {
    return cart.getCart(uid(user));
  }

  @PutMapping
  public List<CartLine> setCart(@CurrentUser AuthUser user, @Valid @RequestBody CartRequests.SyncCart dto) {
    return cart.setCart(uid(user), toItems(dto));
  }

  @DeleteMapping
  public List<CartLine> clearCart(@CurrentUser AuthUser user) {
    return cart.clear(uid(user));
  }

  /** Thêm sản phẩm vào giỏ (cộng dồn số lượng) */
  @PostMapping("/items")
  @ResponseStatus(HttpStatus.CREATED)
  public List<CartLine> addItem(
      @CurrentUser AuthUser user, @Valid @RequestBody CartRequests.AddCartItem dto) {
    return cart.addItem(uid(user), norm(dto.productId()), dto.quantityOrDefault());
  }

  /** Đặt số lượng một sản phẩm trong giỏ (0 = xóa) */
  @PatchMapping("/items/{productId}")
  public List<CartLine> updateItem(
      @CurrentUser AuthUser user,
      @PathVariable UUID productId,
      @Valid @RequestBody CartRequests.UpdateCartItem dto) {
    return cart.updateItem(uid(user), productId.toString(), dto.quantity());
  }

  @DeleteMapping("/items/{productId}")
  public List<CartLine> removeItem(@CurrentUser AuthUser user, @PathVariable UUID productId) {
    return cart.removeItem(uid(user), productId.toString());
  }

  /** Gộp giỏ của khách vào giỏ trên server (gọi một lần sau khi đăng nhập) */
  @PostMapping("/sync")
  @ResponseStatus(HttpStatus.CREATED)
  public List<CartLine> sync(@CurrentUser AuthUser user, @Valid @RequestBody CartRequests.SyncCart dto) {
    return cart.sync(uid(user), toItems(dto));
  }
}
