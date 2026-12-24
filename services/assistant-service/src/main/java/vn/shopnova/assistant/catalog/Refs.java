package vn.shopnova.assistant.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Dữ liệu tham chiếu của service khác mà trợ lý cần để ghép với sản phẩm (API Composition): danh mục
 * chưa xóa mềm (category-service), thương hiệu chưa xóa mềm (brand-service), mọi gian hàng (shop-service).
 */
public final class Refs {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Category(UUID id, String name, UUID parentId) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Brand(UUID id, String name) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Shop(UUID id, String name, String status, double ratingAvg, UUID ownerId) {}

  public static final Refs EMPTY = new Refs(List.of(), List.of(), List.of());

  private final List<Category> categories;
  private final List<Brand> brands;
  private final List<Shop> shops;
  private final Map<UUID, Category> categoryById;
  private final Map<UUID, Brand> brandById;
  private final Map<UUID, Shop> shopById;

  public Refs(List<Category> categories, List<Brand> brands, List<Shop> shops) {
    this.categories = categories == null ? List.of() : List.copyOf(categories);
    this.brands = brands == null ? List.of() : List.copyOf(brands);
    this.shops = shops == null ? List.of() : List.copyOf(shops);
    this.categoryById = index(this.categories, Category::id);
    this.brandById = index(this.brands, Brand::id);
    this.shopById = index(this.shops, Shop::id);
  }

  private static <T> Map<UUID, T> index(List<T> list, Function<T, UUID> id) {
    Map<UUID, T> m = new LinkedHashMap<>();
    for (T t : list) m.put(id.apply(t), t);
    return m;
  }

  public List<Category> categories() {
    return categories;
  }

  public List<Brand> brands() {
    return brands;
  }

  public List<Shop> shops() {
    return shops;
  }

  /** Danh mục chưa xóa mềm theo id (null nếu đã xóa / không có — như LEFT JOIN bỏ bản ghi đã xóa). */
  public Category category(UUID id) {
    return id == null ? null : categoryById.get(id);
  }

  public Brand brand(UUID id) {
    return id == null ? null : brandById.get(id);
  }

  /** Shop theo id (mọi trạng thái). */
  public Shop shop(UUID id) {
    return id == null ? null : shopById.get(id);
  }
}
