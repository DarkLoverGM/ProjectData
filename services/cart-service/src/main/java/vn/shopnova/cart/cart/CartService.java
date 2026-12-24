package vn.shopnova.cart.cart;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.shopnova.cart.client.ProductClient;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.RealtimePublisher;

/** Giỏ hàng trên server — giống phần giỏ hàng của CustomersService bên NestJS. */
@Service
public class CartService {

  public static final String CART_UPDATED = "cart:updated";

  private final CartItemRepository items;
  private final ProductClient products;
  private final RealtimePublisher realtime;
  private final TransactionTemplate tx;
  private final JdbcTemplate jdbc;

  public CartService(
      CartItemRepository items,
      ProductClient products,
      RealtimePublisher realtime,
      TransactionTemplate tx,
      JdbcTemplate jdbc) {
    this.items = items;
    this.products = products;
    this.realtime = realtime;
    this.tx = tx;
    this.jdbc = jdbc;
  }

  /** Lấy giỏ hàng (kèm giá, ảnh, tồn kho mới nhất từ product-service). */
  public List<CartLine> getCart(UUID userId) {
    List<CartItem> current =
        items.findByUserIdOrderByCreatedAtAscIdAsc(userId).stream().map(CartItemEntity::toItem).toList();
    return hydrate(current);
  }

  /** Thêm sản phẩm: cộng dồn số lượng, không vượt tồn kho. */
  public List<CartLine> addItem(UUID userId, String productId, int quantity) {
    ProductSnapshot product = getPurchasableProduct(productId);
    return mutate(userId, list -> CartRules.add(list, product, quantity));
  }

  /** Đặt số lượng một sản phẩm (0 = xóa); số lượng vượt tồn kho được hạ về tồn kho. */
  public List<CartLine> updateItem(UUID userId, String productId, int quantity) {
    if (quantity <= 0) return removeItem(userId, productId);
    ProductSnapshot product = getPurchasableProduct(productId);
    int next = Math.min(quantity, Math.min(product.stock(), CartRules.MAX_QUANTITY));
    return mutate(userId, list -> CartRules.setQuantity(list, productId, next));
  }

  public List<CartLine> removeItem(UUID userId, String productId) {
    return mutate(userId, list -> CartRules.remove(list, productId));
  }

  public List<CartLine> clear(UUID userId) {
    return mutate(userId, list -> List.of());
  }

  /** Ghi đè toàn bộ giỏ hàng (giữ lại cho client cũ). */
  public List<CartLine> setCart(UUID userId, List<CartItem> input) {
    return mutate(userId, list -> CartRules.dedupe(input));
  }

  /** Gộp giỏ của khách (lưu trên trình duyệt) vào giỏ server — gọi một lần sau khi đăng nhập. */
  public List<CartLine> sync(UUID userId, List<CartItem> localItems) {
    return mutate(userId, list -> CartRules.sync(list, localItems));
  }

  /** Xóa giỏ sau khi đặt hàng (sự kiện order.placed) — gọi TRONG transaction của consumer. */
  public void clearAfterOrder(UUID userId) {
    lockUser(userId);
    items.deleteAllOfUser(userId);
    // RealtimePublisher tự hoãn tới sau commit
    realtime.toUser(userId.toString(), CART_UPDATED, List.of());
  }

  /**
   * Đọc - sửa - ghi giỏ trong một transaction, có khóa advisory theo user (thay cho SELECT FOR UPDATE
   * dòng customer của bản cũ) để các request song song không ghi đè lẫn nhau. Commit xong mới hydrate
   * và phát realtime {@code cart:updated}.
   */
  private List<CartLine> mutate(UUID userId, UnaryOperator<List<CartItem>> change) {
    List<CartItem> next =
        tx.execute(
            s -> {
              lockUser(userId);
              List<CartItemEntity> rows = items.findByUserIdOrderByCreatedAtAscIdAsc(userId);
              List<CartItem> updated = change.apply(rows.stream().map(CartItemEntity::toItem).toList());
              persist(userId, rows, updated);
              return updated;
            });
    List<CartLine> hydrated = hydrate(next);
    realtime.toUser(userId.toString(), CART_UPDATED, hydrated);
    return hydrated;
  }

  private void lockUser(UUID userId) {
    jdbc.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> {}, "cart:" + userId);
  }

  /** Đưa các dòng trong DB về đúng danh sách {@code next} (cả số lượng lẫn thứ tự). */
  private void persist(UUID userId, List<CartItemEntity> rows, List<CartItem> next) {
    Map<String, CartItemEntity> byProduct = new HashMap<>();
    for (CartItemEntity r : rows) byProduct.put(r.getProductId().toString(), r);
    Set<String> keep = new HashSet<>();
    for (CartItem i : next) keep.add(i.productId());

    List<CartItemEntity> removed = rows.stream().filter(r -> !keep.contains(r.getProductId().toString())).toList();
    if (!removed.isEmpty()) items.deleteAllInBatch(removed);

    boolean appendOnly =
        CartOrdering.isAppendOnly(
            rows.stream().map(r -> r.getProductId().toString()).toList(),
            next.stream().map(CartItem::productId).toList());
    Instant last = rows.isEmpty() ? null : rows.get(rows.size() - 1).getCreatedAt();
    Instant base = CartOrdering.startAfter(last, Instant.now());

    List<CartItemEntity> toSave = new ArrayList<>();
    int k = 0;
    for (CartItem i : next) {
      CartItemEntity e = byProduct.get(i.productId());
      if (e == null) {
        toSave.add(
            new CartItemEntity(userId, UUID.fromString(i.productId()), i.quantity(), CartOrdering.nth(base, k++)));
        continue;
      }
      boolean changed = false;
      if (e.getQuantity() != i.quantity()) {
        e.setQuantity(i.quantity());
        changed = true;
      }
      if (!appendOnly) {
        e.setCreatedAt(CartOrdering.nth(base, k++));
        changed = true;
      }
      if (changed) toSave.add(e);
    }
    if (!toSave.isEmpty()) items.saveAll(toSave);
  }

  private ProductSnapshot getPurchasableProduct(String productId) {
    ProductSnapshot product =
        products.lookup(List.of(productId)).stream()
            .filter(p -> productId.equalsIgnoreCase(p.id()) && p.isActive())
            .findFirst()
            .orElseThrow(() -> ApiException.notFound("Sản phẩm không tồn tại hoặc đã ngừng bán"));
    if (product.stock() <= 0) {
      throw ApiException.badRequest("Sản phẩm \"" + product.name() + "\" đã hết hàng");
    }
    return product;
  }

  private List<CartLine> hydrate(List<CartItem> list) {
    if (list.isEmpty()) return List.of();
    Map<String, ProductSnapshot> map =
        products.lookup(list.stream().map(CartItem::productId).distinct().toList()).stream()
            .collect(Collectors.toMap(p -> p.id().toLowerCase(), Function.identity(), (a, b) -> a));
    return CartRules.hydrate(list, map);
  }
}
