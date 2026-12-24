package vn.shopnova.category.client;

import java.util.Map;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import vn.shopnova.common.internal.InternalClient;

/** Gọi product-service: đếm sản phẩm (chưa xóa mềm) thuộc danh mục để chặn xóa (409). */
@Component
public class ProductClient {

  private final InternalClient internal;

  public ProductClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Lỗi kết nối / 5xx → ApiException 503 (lan ra client, không xóa). */
  public long countByCategory(UUID categoryId) {
    Map<String, Number> body =
        internal.service("product-service")
            .get("/internal/products/count?categoryId={id}", new ParameterizedTypeReference<Map<String, Number>>() {}, categoryId);
    Number n = body == null ? null : body.get("count");
    return n == null ? 0 : n.longValue();
  }
}
