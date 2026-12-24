package vn.shopnova.cart.cart.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import vn.shopnova.cart.cart.CartRules;

/** DTO giỏ hàng của /api/customers/me/cart/** (tương đương phần cart trong customer.dto.ts). */
public final class CartRequests {
  private CartRequests() {}

  public record CartItemInput(
      @NotNull(message = "must be a UUID") @Pattern(regexp = Validators.UUID, message = "must be a UUID")
          String productId,
      @NotNull(message = "must be an integer number") @Min(value = 1, message = "must not be less than 1")
          Integer quantity) {}

  public record AddCartItem(
      @NotNull(message = "must be a UUID") @Pattern(regexp = Validators.UUID, message = "must be a UUID")
          String productId,
      @Min(value = 1, message = "must not be less than 1")
          @Max(value = CartRules.MAX_QUANTITY, message = "must not be greater than 999")
          Integer quantity) {
    public int quantityOrDefault() {
      return quantity == null ? 1 : quantity;
    }
  }

  /** 0 = xóa khỏi giỏ */
  public record UpdateCartItem(
      @NotNull(message = "must be an integer number")
          @Min(value = 0, message = "must not be less than 0")
          @Max(value = CartRules.MAX_QUANTITY, message = "must not be greater than 999")
          Integer quantity) {}

  public record SyncCart(
      @NotNull(message = "must be an array")
          @Size(max = 100, message = "must contain no more than 100 elements")
          List<@Valid @NotNull CartItemInput> items) {}
}
