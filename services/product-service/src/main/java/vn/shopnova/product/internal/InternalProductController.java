package vn.shopnova.product.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.product.Product;
import vn.shopnova.product.ProductRepository;
import vn.shopnova.product.ref.RefDataClient;
import vn.shopnova.product.ref.ShopSummary;
import vn.shopnova.product.stock.StockService;

/**
 * API nội bộ của product-service (CONTRACTS.md §3) — chỉ gọi được với header X-Internal-Token.
 * Thông tin shop trong snapshot lấy từ cache shop (1 batch cho cả danh sách); shop-service lỗi khi cache
 * thiếu → 503 (bên gọi như order cần shopOwnerId/shopStatus để kiểm tra, không đoán).
 */
@RestController
@RequestMapping("/internal")
public class InternalProductController {

  private final ProductRepository products;
  private final RefDataClient refs;
  private final StockService stock;

  public InternalProductController(ProductRepository products, RefDataClient refs, StockService stock) {
    this.products = products;
    this.refs = refs;
    this.stock = stock;
  }

  public record IdsBody(@NotNull @Size(max = 1000) List<UUID> ids) {}

  /** Sản phẩm chưa xóa mềm (kể cả isActive=false) theo danh sách id. */
  @PostMapping("/products/lookup")
  @Transactional(readOnly = true)
  public List<ProductSnapshot> lookup(@Valid @RequestBody IdsBody body) {
    List<UUID> ids = body.ids().stream().filter(Objects::nonNull).distinct().toList();
    if (ids.isEmpty()) return List.of();
    return snapshots(products.findByIdInAndDeletedAtIsNull(ids));
  }

  @GetMapping("/products/{id}")
  @Transactional(readOnly = true)
  public ProductSnapshot product(@PathVariable UUID id) {
    Product p = products.findByIdAndDeletedAtIsNull(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
    return snapshots(List.of(p)).get(0);
  }

  /** Số sản phẩm chưa xóa mềm, lọc tùy chọn theo danh mục / thương hiệu. */
  @GetMapping("/products/count")
  public Map<String, Long> count(
      @RequestParam(required = false) UUID categoryId, @RequestParam(required = false) UUID brandId) {
    long n =
        categoryId == null && brandId == null
            ? products.countByDeletedAtIsNull()
            : categoryId != null && brandId != null
                ? products.countByCategoryIdAndBrandIdAndDeletedAtIsNull(categoryId, brandId)
                : categoryId != null
                    ? products.countByCategoryIdAndDeletedAtIsNull(categoryId)
                    : products.countByBrandIdAndDeletedAtIsNull(brandId);
    return Map.of("count", n);
  }

  private List<ProductSnapshot> snapshots(List<Product> list) {
    List<UUID> shopIds = list.stream().map(p -> p.shopId).filter(Objects::nonNull).distinct().toList();
    Map<UUID, ShopSummary> shopMap = shopIds.isEmpty() ? Map.of() : refs.shops(shopIds);
    List<ProductSnapshot> out = new ArrayList<>();
    for (Product p : list) out.add(ProductSnapshot.of(p, p.shopId == null ? null : shopMap.get(p.shopId)));
    return out;
  }

  public record ReserveItem(
      @NotNull UUID productId, @NotNull @Min(value = 1, message = "must not be less than 1") Integer quantity) {}

  public record ReserveBody(@NotNull UUID reservationId, @NotEmpty List<@NotNull @Valid ReserveItem> items) {}

  public record ReleaseBody(@NotNull UUID reservationId) {}

  @PostMapping("/stock/reserve")
  public StockService.Result reserve(@Valid @RequestBody ReserveBody body) {
    return stock.reserve(
        body.reservationId(),
        body.items().stream().map(i -> new StockService.Item(i.productId(), i.quantity())).toList());
  }

  @PostMapping("/stock/release")
  public StockService.Result release(@Valid @RequestBody ReleaseBody body) {
    return stock.release(body.reservationId());
  }
}
