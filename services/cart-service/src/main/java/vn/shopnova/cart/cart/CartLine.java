package vn.shopnova.cart.cart;

/** Một dòng giỏ hàng đã hydrate (giá, ảnh, tồn kho mới nhất) — định dạng GET /api/customers/me/cart. */
public record CartLine(
    String productId, String name, String slug, double price, String image, int stock, int quantity) {}
