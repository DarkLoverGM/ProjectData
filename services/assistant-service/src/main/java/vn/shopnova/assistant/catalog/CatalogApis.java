package vn.shopnova.assistant.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/**
 * Lời gọi API nội bộ {@code /internal/assistant/**} tới các service sở hữu dữ liệu catalog (CONTRACTS.md §3).
 * Mỗi hàm = 1 lời gọi tới đúng 1 service; việc ghép dữ liệu nằm ở {@link CatalogComposer}.
 */
public class CatalogApis {

  static final String PRODUCT = "product-service";
  static final String CATEGORY = "category-service";
  static final String BRAND = "brand-service";
  static final String SHOP = "shop-service";
  static final String CAMPAIGN = "campaign-service";
  static final String REVIEW = "review-service";

  /** Kết quả tìm kiếm của product-service. */
  public record SearchPage(long total, List<ProductRow> items) {
    public SearchPage {
      items = items == null ? List.of() : items;
    }
  }

  private static final ParameterizedTypeReference<List<ProductRow>> ROWS = new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Refs.Category>> CATEGORIES =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Refs.Brand>> BRANDS = new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Refs.Shop>> SHOPS = new ParameterizedTypeReference<>() {};

  private final InternalClient internal;

  public CatalogApis(InternalClient internal) {
    this.internal = internal;
  }

  // ----------------------------------------------------------------- product

  /** Tìm sản phẩm đang bán có chấm điểm liên quan (body = AssistantSearchQuery của product-service). */
  public SearchPage searchProducts(Map<String, Object> query) {
    SearchPage page = internal.service(PRODUCT).post("/internal/assistant/products/search", query, SearchPage.class);
    return page == null ? new SearchPage(0, List.of()) : page;
  }

  /** Sản phẩm chưa xóa mềm (kể cả đang ẩn) theo id / slug; chia lô 500 khóa / lời gọi. */
  public List<ProductRow> resolveProducts(List<String> keys) {
    List<ProductRow> out = new ArrayList<>();
    for (int i = 0; i < keys.size(); i += 500) {
      List<String> chunk = keys.subList(i, Math.min(keys.size(), i + 500));
      List<ProductRow> rows =
          internal.service(PRODUCT).post("/internal/assistant/products/resolve", Map.of("keys", chunk), ROWS);
      if (rows != null) out.addAll(rows);
    }
    return out;
  }

  // ------------------------------------------------------- category / brand / shop

  public List<Refs.Category> categories() {
    return orEmpty(internal.service(CATEGORY).get("/internal/assistant/categories", CATEGORIES));
  }

  public List<Refs.Brand> brands() {
    return orEmpty(internal.service(BRAND).get("/internal/assistant/brands", BRANDS));
  }

  public List<Refs.Shop> shops() {
    return orEmpty(internal.service(SHOP).get("/internal/assistant/shops", SHOPS));
  }

  /** {id, name, description, status, ratingAvg, penaltyPoints, createdAt}; null nếu không có shop khớp. */
  public JsonNode shopInfo(String name) {
    return nullIfNotFound(
        () ->
            internal
                .service(SHOP)
                .call(
                    c ->
                        c.get()
                            .uri(b -> b.path("/internal/assistant/shops/info").queryParam("name", "{n}").build(name))
                            .retrieve()
                            .body(JsonNode.class)));
  }

  /** {id, name, ownerId} của shop đã duyệt; null nếu không có. */
  public JsonNode shopContact(String name) {
    return nullIfNotFound(
        () ->
            internal
                .service(SHOP)
                .call(
                    c ->
                        c.get()
                            .uri(b -> b.path("/internal/assistant/shops/contact").queryParam("name", "{n}").build(name))
                            .retrieve()
                            .body(JsonNode.class)));
  }

  // ------------------------------------------------------- campaign / review

  /** {active: [{name, description, startDate, endDate, minDiscountPercent, products: [{productId, campaignPrice}]}], upcoming} */
  public JsonNode campaigns() {
    return internal.service(CAMPAIGN).get("/internal/assistant/campaigns", JsonNode.class);
  }

  /** [{name, endDate, campaignPrice}] sự kiện đang diễn ra có đăng ký đã duyệt của sản phẩm. */
  public JsonNode campaignsOfProduct(UUID productId) {
    return internal.service(CAMPAIGN).get("/internal/assistant/campaigns/by-product/{id}", JsonNode.class, productId);
  }

  /** {ratedCount, commentCount, distribution, recent, negative} */
  public JsonNode reviewSummary(UUID productId) {
    return internal.service(REVIEW).get("/internal/assistant/reviews/{id}", JsonNode.class, productId);
  }

  /** {"<productId>": {praise?, complaint?}} */
  public JsonNode reviewHighlights(List<UUID> productIds) {
    return internal
        .service(REVIEW)
        .post("/internal/assistant/reviews/highlights", Map.of("productIds", productIds), JsonNode.class);
  }

  // ----------------------------------------------------------------- helpers

  private static <T> List<T> orEmpty(List<T> list) {
    return list == null ? List.of() : list;
  }

  private static JsonNode nullIfNotFound(java.util.function.Supplier<JsonNode> call) {
    try {
      return call.get();
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
  }
}
