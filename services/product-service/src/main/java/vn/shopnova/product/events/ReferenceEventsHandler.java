package vn.shopnova.product.events;

import static vn.shopnova.product.events.Payloads.uuid;

import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.product.ProductRepository;
import vn.shopnova.product.ref.RefDataClient;

/**
 * Dữ liệu tham chiếu đổi ở service khác (CONTRACTS.md §4, §7):
 *
 * <ul>
 *   <li>{@code category.changed {categoryId}}, {@code brand.changed {brandId}}, {@code shop.changed {shopId}}
 *       → xóa cache tương ứng.
 *   <li>Thay cho FK {@code ON DELETE SET NULL} của DB chung cũ: nếu có sản phẩm còn trỏ tới danh mục /
 *       thương hiệu đó, hỏi lại service sở hữu; không còn tồn tại (đã xóa vĩnh viễn) → gỡ
 *       {@code categoryId} / {@code brandId} = null. Service đích lỗi → ném lỗi, sự kiện được giao lại.
 * </ul>
 */
@Component
public class ReferenceEventsHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(ReferenceEventsHandler.class);

  public static final String CATEGORY_CHANGED = "category.changed";
  public static final String BRAND_CHANGED = "brand.changed";
  public static final String SHOP_CHANGED = "shop.changed";

  private final RefDataClient refs;
  private final ProductRepository products;
  private final JdbcTemplate jdbc;

  public ReferenceEventsHandler(RefDataClient refs, ProductRepository products, JdbcTemplate jdbc) {
    this.refs = refs;
    this.products = products;
    this.jdbc = jdbc;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(CATEGORY_CHANGED, BRAND_CHANGED, SHOP_CHANGED);
  }

  @Override
  public void handle(DomainEvent event) {
    switch (event.type()) {
      case CATEGORY_CHANGED -> {
        UUID id = uuid(event.payload(), "categoryId");
        if (id == null) return;
        refs.evictCategory(id);
        if (products.existsByCategoryId(id) && refs.categoryFresh(id) == null) {
          int n = jdbc.update("UPDATE products SET \"categoryId\" = NULL WHERE \"categoryId\" = ?", id);
          log.info("Danh mục {} đã bị xóa vĩnh viễn — gỡ khỏi {} sản phẩm", id, n);
        }
      }
      case BRAND_CHANGED -> {
        UUID id = uuid(event.payload(), "brandId");
        if (id == null) return;
        refs.evictBrand(id);
        if (products.existsByBrandId(id) && refs.brandFresh(id) == null) {
          int n = jdbc.update("UPDATE products SET \"brandId\" = NULL WHERE \"brandId\" = ?", id);
          log.info("Thương hiệu {} đã bị xóa vĩnh viễn — gỡ khỏi {} sản phẩm", id, n);
        }
      }
      case SHOP_CHANGED -> refs.evictShop(uuid(event.payload(), "shopId"));
      default -> { }
    }
  }
}
