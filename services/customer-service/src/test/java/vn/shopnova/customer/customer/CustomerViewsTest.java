package vn.shopnova.customer.customer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.customer.customer.dto.CustomerRequests;
import vn.shopnova.common.error.ApiException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomerViewsTest {

  @Test
  void jsonHasEntityFieldsWithoutCart() {
    Customer c = new Customer();
    c.setUserId(UUID.randomUUID());
    c.setFullName("An");
    c.setDateOfBirth(LocalDate.of(2000, 1, 2));
    var m = CustomerViews.full(c);
    assertThat(m)
        .containsOnlyKeys(
            "id", "createdAt", "updatedAt", "userId", "fullName", "phone", "email", "address", "city",
            "district", "ward", "dateOfBirth", "gender", "loyaltyPoints");
    assertThat(m.get("dateOfBirth")).isEqualTo("2000-01-02");
  }

  @Test
  void applyParsesIsoDateAndKeepsUnsentFields() {
    Customer c = new Customer();
    c.setFullName("Cũ");
    c.setPhone("0900000000");
    CustomerService.apply(
        c,
        new CustomerRequests.UpdateCustomer(
            null, null, null, "HN", null, null, null, "1999-12-31T00:00:00.000Z", "male"));
    assertThat(c.getFullName()).isEqualTo("Cũ");
    assertThat(c.getPhone()).isEqualTo("0900000000");
    assertThat(c.getAddress()).isEqualTo("HN");
    assertThat(c.getDateOfBirth()).isEqualTo(LocalDate.of(1999, 12, 31));
  }

  @Test
  void applyRejectsInvalidDate() {
    Customer c = new Customer();
    assertThatThrownBy(
            () ->
                CustomerService.apply(
                    c,
                    new CustomerRequests.UpdateCustomer(
                        null, null, null, null, null, null, null, "1999-13-45", null)))
        .isInstanceOf(ApiException.class);
  }
}
