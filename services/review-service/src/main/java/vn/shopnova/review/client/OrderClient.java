package vn.shopnova.review.client;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.shopnova.common.internal.InternalClient;

/** Gọi order-service: kiểm tra Verified Purchase cho bình luận. */
@Component
public class OrderClient {

  private final InternalClient internal;

  public OrderClient(InternalClient internal) {
    this.internal = internal;
  }

  /** Có đơn {@code delivered} của user chứa sản phẩm? Lỗi kết nối → 503 (ném tiếp). */
  @SuppressWarnings("rawtypes")
  public boolean hasPurchased(UUID userId, UUID productId) {
    Map res =
        internal.service("order-service")
            .get("/internal/orders/purchased?userId={u}&productId={p}", Map.class, userId, productId);
    return res != null && Boolean.TRUE.equals(res.get("purchased"));
  }
}
