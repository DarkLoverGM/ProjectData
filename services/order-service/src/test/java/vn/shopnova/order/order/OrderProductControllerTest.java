package vn.shopnova.order.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.order.client.ProductClient;
import vn.shopnova.order.client.ProductSnapshot;

/** GET /api/orders/product/{id}: order-service lấy sản phẩm từ product-service qua ProductClient. */
class OrderProductControllerTest {

  private final ProductClient products = mock(ProductClient.class);
  private final OrderProductController controller = new OrderProductController(products);

  @Test
  void returnsPriceFieldsFromProductService() {
    UUID id = UUID.randomUUID();
    ProductSnapshot p = new ProductSnapshot(id, "Chuột", "chuot", "SKU1", new BigDecimal("150000"),
        new BigDecimal("120000"), 7, 0, null, List.of(), true, "approved", null, null, null, null,
        null, null, null);
    when(products.lookupProducts(List.of(id))).thenReturn(List.of(p));

    OrderProductController.OrderProductView view = controller.getProduct(id);

    assertThat(view.id()).isEqualTo(id);
    assertThat(view.effectivePrice()).isEqualByComparingTo("120000");
    assertThat(view.stock()).isEqualTo(7);
  }

  @Test
  void missingProductIs404() {
    UUID id = UUID.randomUUID();
    when(products.lookupProducts(List.of(id))).thenReturn(List.of());

    assertThatThrownBy(() -> controller.getProduct(id))
        .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND));
  }
}
