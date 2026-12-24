package vn.shopnova.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ShopServiceTest {

  @Test
  void penaltyOfTenOrMoreAlwaysSuspends() {
    assertThat(ShopService.nextStatus(9, Shop.APPROVED)).isEqualTo(Shop.APPROVED);
    assertThat(ShopService.nextStatus(10, Shop.APPROVED)).isEqualTo(Shop.SUSPENDED);
    assertThat(ShopService.nextStatus(15, Shop.PENDING)).isEqualTo(Shop.SUSPENDED);
    assertThat(ShopService.nextStatus(0, Shop.PENDING)).isEqualTo(Shop.PENDING);
  }
}
