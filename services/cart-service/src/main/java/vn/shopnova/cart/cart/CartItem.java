package vn.shopnova.cart.cart;

/** Một dòng giỏ hàng (productId dạng UUID chữ thường, số lượng) — logic thuần, không phải entity. */
public record CartItem(String productId, int quantity) {}
