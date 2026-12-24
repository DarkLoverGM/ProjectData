package vn.shopnova.review.client;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/** Gọi product-service {@code GET /internal/products/{id}}: sản phẩm (chưa xóa mềm) còn tồn tại + chủ shop. */
@Component
public class ProductClient {

  private final InternalClient internal;

  public ProductClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Thông tin tối thiểu cần cho bình luận. {@code shopOwnerId} null nếu là sản phẩm của Sàn. */
  public record ProductRef(UUID id, UUID shopOwnerId) {}

  /** Không có (404) → null; product-service lỗi → 503 ném tiếp (không tạo bình luận mù). */
  @SuppressWarnings("rawtypes")
  public ProductRef find(UUID productId) {
    Map res;
    try {
      res = internal.service("product-service").get("/internal/products/{id}", Map.class, productId);
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
    if (res == null || res.get("id") == null) return null;
    Object owner = res.get("shopOwnerId");
    return new ProductRef(
        UUID.fromString(res.get("id").toString()), owner == null ? null : UUID.fromString(owner.toString()));
  }
}
