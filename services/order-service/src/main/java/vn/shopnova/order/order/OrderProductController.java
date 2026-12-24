package vn.shopnova.order.order;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.order.client.ProductClient;
import vn.shopnova.order.client.ProductSnapshot;

/**
 * API minh họa giao tiếp đồng bộ order-service → product-service (Lab 01/03:
 * {@code GET /api/orders/product/{id}}). order-service KHÔNG đọc product_db mà gọi
 * {@code POST /internal/products/lookup} qua RestClient + Eureka ({@link ProductClient}); lỗi kết nối
 * → 503, sản phẩm không tồn tại → 404 (xử lý bởi InternalClient + GlobalExceptionHandler dùng chung).
 */
@RestController
@RequestMapping("/api/orders")
public class OrderProductController {

  /** Chỉ những trường order-service cần để tính tiền đơn hàng. */
  public record OrderProductView(
      UUID id, String name, BigDecimal price, BigDecimal salePrice, BigDecimal effectivePrice,
      int stock, boolean isActive) {

    static OrderProductView of(ProductSnapshot p) {
      return new OrderProductView(
          p.id(), p.name(), p.price(), p.salePrice(), p.effectivePrice(), p.stock(), p.isActive());
    }
  }

  private final ProductClient products;

  public OrderProductController(ProductClient products) {
    this.products = products;
  }

  @GetMapping("/product/{id}")
  public OrderProductView getProduct(@PathVariable UUID id) {
    return products.lookupProducts(List.of(id)).stream()
        .filter(p -> id.equals(p.id()))
        .findFirst()
        .map(OrderProductView::of)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm: " + id));
  }
}
