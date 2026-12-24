package vn.shopnova.order.client;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.internal.InternalClient;

/** API nội bộ của product-service mà order-service dùng (docs/CONTRACTS.md §3, §6). */
@Component
public class ProductClient {

  public static final String SERVICE = "product-service";

  private final InternalClient internal;

  public ProductClient(InternalClient internal) {
    this.internal = internal;
  }

  public record StockItem(UUID productId, int quantity) {}

  /** ProductSnapshot của sản phẩm chưa xóa mềm (kể cả isActive=false). */
  public List<ProductSnapshot> lookupProducts(Collection<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    List<ProductSnapshot> list = internal.service(SERVICE).post(
        "/internal/products/lookup", Map.of("ids", ids), new ParameterizedTypeReference<List<ProductSnapshot>>() {});
    return list == null ? List.of() : list;
  }

  /** Trừ kho nguyên tử cho cả giỏ; thiếu hàng → 400 (ném lại nguyên văn cho client). */
  public void reserveStock(UUID reservationId, List<StockItem> items) {
    internal.service(SERVICE).post(
        "/internal/stock/reserve", Map.of("reservationId", reservationId, "items", items), JsonNode.class);
  }

  /** Bù trừ saga: trả lại kho đã đặt chỗ (idempotent). */
  public void releaseStock(UUID reservationId) {
    internal.service(SERVICE).post("/internal/stock/release", Map.of("reservationId", reservationId), JsonNode.class);
  }

  public long countProducts() {
    JsonNode res = internal.service(SERVICE).get("/internal/products/count", JsonNode.class);
    return res == null ? 0 : res.path("count").asLong(0);
  }
}
