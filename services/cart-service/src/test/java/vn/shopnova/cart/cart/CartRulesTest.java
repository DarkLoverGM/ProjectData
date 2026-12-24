package vn.shopnova.cart.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.shopnova.common.error.ApiException;

class CartRulesTest {

  static ProductSnapshot product(String id, int stock) {
    return new ProductSnapshot(id, "SP " + id, "sp-" + id, new BigDecimal("100000.00"), null, stock, null, List.of("a.png"), true);
  }

  @Test
  void addAccumulatesAndCapsAtStock() {
    List<CartItem> items = CartRules.add(List.of(), product("p1", 5), 3);
    assertThat(items).containsExactly(new CartItem("p1", 3));
    items = CartRules.add(items, product("p1", 5), 4);
    assertThat(items).containsExactly(new CartItem("p1", 5));
  }

  @Test
  void addFailsWhenAlreadyAtMax() {
    List<CartItem> items = List.of(new CartItem("p1", 5));
    assertThatThrownBy(() -> CartRules.add(items, product("p1", 5), 1))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("Giỏ hàng đã có 5 sản phẩm \"SP p1\"");
  }

  @Test
  void addFailsWhenTooManyDistinctItems() {
    List<CartItem> items = new ArrayList<>();
    for (int i = 0; i < CartRules.MAX_ITEMS; i++) items.add(new CartItem("x" + i, 1));
    assertThatThrownBy(() -> CartRules.add(items, product("new", 5), 1))
        .hasMessage("Giỏ hàng tối đa 100 sản phẩm khác nhau");
    // sản phẩm đã có thì vẫn cộng được
    assertThat(CartRules.add(items, product("x0", 5), 1).get(0).quantity()).isEqualTo(2);
  }

  @Test
  void setQuantityRequiresExistingItem() {
    assertThatThrownBy(() -> CartRules.setQuantity(List.of(), "p1", 2))
        .isInstanceOf(ApiException.class)
        .hasMessage("Sản phẩm không có trong giỏ hàng");
  }

  @Test
  void dedupeDropsNonPositiveLastWinsAndCaps() {
    List<CartItem> out =
        CartRules.dedupe(
            List.of(new CartItem("a", 2), new CartItem("b", 0), new CartItem("a", 5000), new CartItem("c", 1)));
    assertThat(out).containsExactly(new CartItem("a", 999), new CartItem("c", 1));
  }

  @Test
  void syncKeepsLargerQuantityAndServerOrder() {
    List<CartItem> server = List.of(new CartItem("a", 3), new CartItem("b", 1));
    List<CartItem> local = List.of(new CartItem("b", 4), new CartItem("a", 1), new CartItem("c", 2));
    assertThat(CartRules.sync(server, local))
        .containsExactly(new CartItem("a", 3), new CartItem("b", 4), new CartItem("c", 2));
  }

  @Test
  void syncLimitsTo100Items() {
    List<CartItem> server = new ArrayList<>();
    for (int i = 0; i < 99; i++) server.add(new CartItem("s" + i, 1));
    List<CartItem> out = CartRules.sync(server, List.of(new CartItem("l1", 1), new CartItem("l2", 1)));
    assertThat(out).hasSize(100);
    assertThat(out.get(99).productId()).isEqualTo("l1");
  }

  @Test
  void hydrateSkipsInactiveOutOfStockMissingAndClampsQuantity() {
    ProductSnapshot sale =
        new ProductSnapshot("a", "A", "a", new BigDecimal("200.00"), new BigDecimal("150.50"), 2, "thumb.png", List.of(), true);
    ProductSnapshot inactive =
        new ProductSnapshot("b", "B", "b", BigDecimal.TEN, null, 9, null, List.of(), false);
    ProductSnapshot empty = product("c", 0);
    ProductSnapshot plain = product("d", 10);
    List<CartLine> lines =
        CartRules.hydrate(
            List.of(new CartItem("a", 5), new CartItem("b", 1), new CartItem("c", 1), new CartItem("d", 1), new CartItem("zz", 1)),
            Map.of("a", sale, "b", inactive, "c", empty, "d", plain));
    assertThat(lines).hasSize(2);
    assertThat(lines.get(0)).isEqualTo(new CartLine("a", "A", "a", 150.5, "thumb.png", 2, 2));
    assertThat(lines.get(1).image()).isEqualTo("a.png");
    assertThat(lines.get(1).price()).isEqualTo(100000.0);
  }
}
