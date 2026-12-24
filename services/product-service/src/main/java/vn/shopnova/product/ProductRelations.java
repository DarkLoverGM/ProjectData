package vn.shopnova.product;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.shopnova.product.ref.BrandSummary;
import vn.shopnova.product.ref.CategorySummary;
import vn.shopnova.product.ref.RefDataClient;
import vn.shopnova.product.ref.ShopSummary;

/**
 * Gắn quan hệ {@code category} / {@code brand} / {@code shop} vào sản phẩm (như leftJoinAndSelect của
 * TypeORM — danh mục / thương hiệu đã xóa mềm thành {@code null}). Dữ liệu thuộc service khác: mỗi loại
 * quan hệ tối đa 1 lời gọi batch cho cả trang (qua cache Redis). Service đích lỗi → quan hệ = null, trang
 * vẫn trả về.
 */
@Component
public class ProductRelations {

  public enum Rel { CATEGORY, BRAND, SHOP }

  private final RefDataClient refs;

  public ProductRelations(RefDataClient refs) {
    this.refs = refs;
  }

  public <C extends Collection<Product>> C attach(C products, Rel... rels) {
    Set<Rel> set = Set.of(rels);
    if (products.isEmpty()) return products;
    if (set.contains(Rel.CATEGORY)) {
      Set<UUID> ids = ids(products, p -> p.categoryId);
      Map<UUID, CategorySummary> map =
          ids.isEmpty() ? Map.of() : refs.orEmpty("danh mục", () -> refs.categories(ids));
      products.forEach(p -> {
        CategorySummary c = p.categoryId == null ? null : map.get(p.categoryId);
        p.with("category", c == null || c.deleted() ? null : c);
      });
    }
    if (set.contains(Rel.BRAND)) {
      Set<UUID> ids = ids(products, p -> p.brandId);
      Map<UUID, BrandSummary> map =
          ids.isEmpty() ? Map.of() : refs.orEmpty("thương hiệu", () -> refs.brands(ids));
      products.forEach(p -> {
        BrandSummary b = p.brandId == null ? null : map.get(p.brandId);
        p.with("brand", b == null || b.deleted() ? null : b);
      });
    }
    if (set.contains(Rel.SHOP)) {
      Set<UUID> ids = ids(products, p -> p.shopId);
      Map<UUID, ShopSummary> map =
          ids.isEmpty() ? Map.of() : refs.orEmpty("gian hàng", () -> refs.shops(ids));
      products.forEach(p -> p.with("shop", p.shopId == null ? null : map.get(p.shopId)));
    }
    return products;
  }

  public Product attach(Product p, Rel... rels) {
    attach(List.of(p), rels);
    return p;
  }

  private static Set<UUID> ids(Collection<Product> products, Function<Product, UUID> fn) {
    return products.stream().map(fn).filter(Objects::nonNull).collect(Collectors.toSet());
  }
}
