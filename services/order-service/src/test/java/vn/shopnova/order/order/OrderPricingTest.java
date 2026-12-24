package vn.shopnova.order.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.order.client.ProductSnapshot;
import vn.shopnova.order.order.OrderDtos.OrderItemDto;
import vn.shopnova.order.order.OrderPricing.SplitOrder;

class OrderPricingTest {

  static final UUID BUYER = UUID.randomUUID();
  static final UUID SHOP_A = UUID.randomUUID();
  static final UUID OWNER_A = UUID.randomUUID();
  static final UUID SHOP_B = UUID.randomUUID();

  static ProductSnapshot product(String name, long price, Long sale, int stock, UUID shopId, UUID ownerId) {
    return new ProductSnapshot(UUID.randomUUID(), name, name, name, BigDecimal.valueOf(price),
        sale == null ? null : BigDecimal.valueOf(sale), stock, 0, null, List.of("img.png"), true,
        "approved", null, null, shopId, ownerId, null, null, null);
  }

  static OrderItemDto item(ProductSnapshot p, int q) {
    return new OrderItemDto(p.id().toString(), q);
  }

  @Test
  void splitsByShopInCartOrderAndAppliesCouponToFirstOrderOnly() {
    ProductSnapshot a1 = product("A1", 200_000, 150_000L, 10, SHOP_A, OWNER_A); // giá sale
    ProductSnapshot platform = product("P", 600_000, null, 10, null, null);
    ProductSnapshot a2 = product("A2", 100_000, null, 10, SHOP_A, OWNER_A);
    ProductSnapshot b1 = product("B1", 50_000, null, 10, SHOP_B, UUID.randomUUID());
    Map<UUID, ProductSnapshot> products = Map.of(a1.id(), a1, platform.id(), platform, a2.id(), a2, b1.id(), b1);

    OrderPricing.Cart cart = OrderPricing.groupByShop(
        List.of(item(a1, 2), item(platform, 1), item(a2, 1), item(b1, 1)), products, BUYER);

    assertThat(cart.grandSubtotal()).isEqualByComparingTo("1050000");
    assertThat(cart.groups()).extracting(OrderPricing.Group::shopId).containsExactly(SHOP_A, null, SHOP_B);

    List<SplitOrder> splits = OrderPricing.split(cart, BigDecimal.valueOf(100_000));
    SplitOrder a = splits.get(0);
    assertThat(a.subtotal()).isEqualByComparingTo("400000");
    assertThat(a.discountAmount()).isEqualByComparingTo("100000");
    assertThat(a.shippingFee()).isEqualByComparingTo("30000"); // < 500k
    assertThat(a.totalAmount()).isEqualByComparingTo("330000");
    assertThat(a.platformFee()).isEqualByComparingTo("20000"); // 5%
    assertThat(a.carriesCoupon()).isTrue();

    SplitOrder p = splits.get(1);
    assertThat(p.discountAmount()).isEqualByComparingTo("0");
    assertThat(p.shippingFee()).isEqualByComparingTo("0"); // ≥ 500k
    assertThat(p.platformFee()).isEqualByComparingTo("0"); // hàng của Sàn
    assertThat(p.carriesCoupon()).isFalse();

    SplitOrder b = splits.get(2);
    assertThat(b.totalAmount()).isEqualByComparingTo("80000");
    assertThat(b.platformFee()).isEqualByComparingTo("2500");

    BigDecimal paid = splits.stream().map(SplitOrder::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(OrderPricing.earnedPoints(paid)).isEqualTo(101); // 1.010.000 / 10.000
  }

  @Test
  void discountOnFirstOrderIsCappedAtItsSubtotal() {
    ProductSnapshot a = product("A", 50_000, null, 5, SHOP_A, OWNER_A);
    OrderPricing.Cart cart = OrderPricing.groupByShop(List.of(item(a, 1)), Map.of(a.id(), a), BUYER);
    SplitOrder s = OrderPricing.split(cart, BigDecimal.valueOf(80_000)).get(0);
    assertThat(s.discountAmount()).isEqualByComparingTo("50000");
    assertThat(s.totalAmount()).isEqualByComparingTo("30000"); // chỉ còn phí ship
  }

  @Test
  void platformFeeIsRounded() {
    assertThat(OrderPricing.platformFee(SHOP_A, new BigDecimal("12345"))).isEqualByComparingTo("617");
    assertThat(OrderPricing.platformFee(SHOP_A, new BigDecimal("12350"))).isEqualByComparingTo("618");
    assertThat(OrderPricing.sellerPayout(new BigDecimal("400000"), new BigDecimal("20000")))
        .isEqualByComparingTo("380000");
  }

  @Test
  void rejectsMissingInactiveOwnAndOutOfStockProducts() {
    ProductSnapshot own = product("Của tôi", 10_000, null, 5, SHOP_A, BUYER);
    ProductSnapshot few = product("Ít hàng", 10_000, null, 2, SHOP_B, UUID.randomUUID());

    assertThatThrownBy(() -> OrderPricing.groupByShop(
        List.of(new OrderItemDto(UUID.randomUUID().toString(), 1)), Map.of(), BUYER))
        .isInstanceOf(ApiException.class).hasMessage("Sản phẩm không tồn tại hoặc đã ngừng bán");
    assertThatThrownBy(() -> OrderPricing.groupByShop(List.of(item(own, 1)), Map.of(own.id(), own), BUYER))
        .hasMessage("Bạn không thể tự mua sản phẩm \"Của tôi\" thuộc gian hàng của chính mình");
    assertThatThrownBy(() -> OrderPricing.groupByShop(List.of(item(few, 3)), Map.of(few.id(), few), BUYER))
        .hasMessage("Sản phẩm \"Ít hàng\" chỉ còn 2 sản phẩm trong kho");
  }

  @Test
  void stockItemsAggregatesDuplicateLines() {
    ProductSnapshot a = product("A", 1, null, 9, null, null);
    ProductSnapshot b = product("B", 1, null, 9, null, null);
    assertThat(OrderService.stockItems(List.of(item(a, 1), item(b, 2), item(a, 3))))
        .extracting(i -> i.productId() + ":" + i.quantity())
        .containsExactly(a.id() + ":4", b.id() + ":2");
  }
}
