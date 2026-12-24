package vn.shopnova.cart.cart;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import vn.shopnova.common.error.ApiException;

/** Quy tắc thuần (không I/O) của giỏ hàng, giống CustomersService bên NestJS. */
public final class CartRules {

  /** Số lượng tối đa của một sản phẩm trong giỏ */
  public static final int MAX_QUANTITY = 999;
  /** Số sản phẩm khác nhau tối đa */
  public static final int MAX_ITEMS = 100;

  private CartRules() {}

  /** Thêm sản phẩm: cộng dồn số lượng, không vượt tồn kho / MAX_QUANTITY. */
  public static List<CartItem> add(List<CartItem> items, ProductSnapshot product, int quantity) {
    String productId = product.id();
    CartItem existing = items.stream().filter(i -> i.productId().equals(productId)).findFirst().orElse(null);
    int current = existing == null ? 0 : existing.quantity();
    int max = Math.min(product.stock(), MAX_QUANTITY);
    if (current >= max) {
      throw ApiException.badRequest(
          "Giỏ hàng đã có " + current + " sản phẩm \"" + product.name() + "\", đã đạt tối đa có thể mua");
    }
    if (existing == null && items.size() >= MAX_ITEMS) {
      throw ApiException.badRequest("Giỏ hàng tối đa " + MAX_ITEMS + " sản phẩm khác nhau");
    }
    int next = Math.min(current + quantity, max);
    List<CartItem> out = new ArrayList<>();
    if (existing != null) {
      for (CartItem i : items) {
        out.add(i.productId().equals(productId) ? new CartItem(productId, next) : i);
      }
    } else {
      out.addAll(items);
      out.add(new CartItem(productId, next));
    }
    return out;
  }

  /** Đặt số lượng (đã được kẹp theo tồn kho); 404 nếu sản phẩm chưa có trong giỏ. */
  public static List<CartItem> setQuantity(List<CartItem> items, String productId, int next) {
    if (items.stream().noneMatch(i -> i.productId().equals(productId))) {
      throw ApiException.notFound("Sản phẩm không có trong giỏ hàng");
    }
    return items.stream()
        .map(i -> i.productId().equals(productId) ? new CartItem(productId, next) : i)
        .toList();
  }

  public static List<CartItem> remove(List<CartItem> items, String productId) {
    return items.stream().filter(i -> !i.productId().equals(productId)).toList();
  }

  /** Bỏ dòng quantity ≤ 0, gộp trùng (dòng sau thắng), kẹp MAX_QUANTITY. */
  public static List<CartItem> dedupe(List<CartItem> input) {
    Map<String, Integer> map = new LinkedHashMap<>();
    if (input != null) {
      for (CartItem i : input) {
        if (i.quantity() > 0) map.put(i.productId(), Math.min(i.quantity(), MAX_QUANTITY));
      }
    }
    return map.entrySet().stream().map(e -> new CartItem(e.getKey(), e.getValue())).toList();
  }

  /** Gộp giỏ cục bộ vào giỏ server: lấy số lượng lớn hơn, tối đa MAX_ITEMS dòng. */
  public static List<CartItem> sync(List<CartItem> serverItems, List<CartItem> localItems) {
    Map<String, Integer> merged = new LinkedHashMap<>();
    for (CartItem i : serverItems) merged.put(i.productId(), i.quantity());
    for (CartItem i : dedupe(localItems)) {
      int existing = merged.getOrDefault(i.productId(), 0);
      merged.put(i.productId(), Math.max(existing, i.quantity()));
    }
    return merged.entrySet().stream()
        .limit(MAX_ITEMS)
        .map(e -> new CartItem(e.getKey(), e.getValue()))
        .toList();
  }

  /** Ghép thông tin sản phẩm; bỏ sản phẩm không còn bán hoặc hết hàng, hạ số lượng về tồn kho. */
  public static List<CartLine> hydrate(List<CartItem> items, Map<String, ProductSnapshot> products) {
    List<CartLine> out = new ArrayList<>();
    for (CartItem item : items) {
      ProductSnapshot p = products.get(item.productId());
      if (p == null || !p.isActive() || p.stock() <= 0) continue;
      var price = p.salePrice() != null ? p.salePrice() : p.price();
      String image =
          p.thumbnailUrl() != null
              ? p.thumbnailUrl()
              : (p.images() != null && !p.images().isEmpty() ? p.images().get(0) : null);
      out.add(
          new CartLine(
              p.id(),
              p.name(),
              p.slug(),
              price == null ? 0 : price.doubleValue(),
              image,
              p.stock(),
              Math.min(p.stock(), item.quantity())));
    }
    return out;
  }
}
