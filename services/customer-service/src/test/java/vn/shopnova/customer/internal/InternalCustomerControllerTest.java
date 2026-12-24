package vn.shopnova.customer.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InternalCustomerControllerTest {

  @Test
  void parseSkipsInvalidNullAndDuplicateIds() {
    UUID a = UUID.randomUUID();
    assertThat(InternalCustomerController.parse(Arrays.asList(a.toString(), "x", null, a.toString())))
        .containsExactly(a);
    assertThat(InternalCustomerController.parse(null)).isEmpty();
  }
}
