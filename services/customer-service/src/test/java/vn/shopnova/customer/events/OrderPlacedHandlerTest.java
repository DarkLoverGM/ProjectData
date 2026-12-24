package vn.shopnova.customer.events;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.shopnova.customer.customer.Customer;

class OrderPlacedHandlerTest {

  @Test
  void fillsMissingContactAndAddsPoints() {
    Customer c = new Customer();
    c.setAddress("Địa chỉ cũ");
    c.setLoyaltyPoints(10);
    OrderPlacedHandler.apply(
        c, new OrderPlacedHandler.Payload("u", "c", 25, " 0901234567 ", "Địa chỉ mới"));
    assertThat(c.getPhone()).isEqualTo("0901234567");
    assertThat(c.getAddress()).isEqualTo("Địa chỉ cũ");
    assertThat(c.getLoyaltyPoints()).isEqualTo(35);
  }

  @Test
  void blankContactAndMissingPointsAreIgnored() {
    Customer c = new Customer();
    c.setLoyaltyPoints(3);
    OrderPlacedHandler.apply(c, new OrderPlacedHandler.Payload("u", "c", null, "  ", null));
    assertThat(c.getPhone()).isNull();
    assertThat(c.getAddress()).isNull();
    assertThat(c.getLoyaltyPoints()).isEqualTo(3);
  }
}
