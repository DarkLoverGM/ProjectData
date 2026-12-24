package vn.shopnova.cart.cart;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CartOrderingTest {

  @Test
  void appendRemoveAndQuantityChangesKeepOrder() {
    assertThat(CartOrdering.isAppendOnly(List.of("a", "b"), List.of("a", "b", "c"))).isTrue();
    assertThat(CartOrdering.isAppendOnly(List.of("a", "b", "c"), List.of("a", "c"))).isTrue();
    assertThat(CartOrdering.isAppendOnly(List.of("a", "b"), List.of())).isTrue();
    assertThat(CartOrdering.isAppendOnly(List.of(), List.of("x", "y"))).isTrue();
  }

  @Test
  void reorderOrNewItemBeforeExistingNeedsRenumbering() {
    assertThat(CartOrdering.isAppendOnly(List.of("a", "b"), List.of("b", "a"))).isFalse();
    assertThat(CartOrdering.isAppendOnly(List.of("a", "b"), List.of("c", "a", "b"))).isFalse();
    assertThat(CartOrdering.isAppendOnly(List.of("a", "b"), List.of("a", "c", "b"))).isFalse();
  }

  @Test
  void startAfterIsStrictlyLaterThanLastRow() {
    Instant now = Instant.parse("2026-01-01T00:00:00.000000Z");
    Instant last = Instant.parse("2026-01-01T00:00:05.123456Z");
    assertThat(CartOrdering.startAfter(last, now)).isEqualTo(Instant.parse("2026-01-01T00:00:05.123457Z"));
    assertThat(CartOrdering.startAfter(null, Instant.parse("2026-01-01T00:00:00.1234567Z")))
        .isEqualTo(Instant.parse("2026-01-01T00:00:00.123456Z"));
    assertThat(CartOrdering.nth(now, 3)).isEqualTo(Instant.parse("2026-01-01T00:00:00.000003Z"));
  }

  @Test
  void syncResultIsAppendOnlyRelativeToServerCart() {
    List<CartItem> server = List.of(new CartItem("a", 1), new CartItem("b", 2));
    List<CartItem> merged = CartRules.sync(server, List.of(new CartItem("c", 1), new CartItem("a", 5)));
    assertThat(
            CartOrdering.isAppendOnly(
                server.stream().map(CartItem::productId).toList(),
                merged.stream().map(CartItem::productId).toList()))
        .isTrue();
  }
}
