package vn.shopnova.cart.client;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import vn.shopnova.cart.cart.ProductSnapshot;
import vn.shopnova.common.internal.InternalClient;

/**
 * product-service {@code POST /internal/products/lookup}. Không cache: giá / tồn kho phải mới nhất.
 * product-service lỗi → ApiException 503 (giỏ hàng không hydrate được thì báo lỗi như v1).
 */
@Component
public class ProductClient {

  private static final ParameterizedTypeReference<List<ProductSnapshot>> PRODUCTS =
      new ParameterizedTypeReference<>() {};

  private final InternalClient internal;

  public ProductClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Sản phẩm chưa xóa mềm (kể cả isActive=false). */
  public List<ProductSnapshot> lookup(Collection<String> ids) {
    if (ids.isEmpty()) return List.of();
    List<ProductSnapshot> res =
        internal.service("product-service").post("/internal/products/lookup", Map.of("ids", ids), PRODUCTS);
    return res == null ? List.of() : res;
  }
}
