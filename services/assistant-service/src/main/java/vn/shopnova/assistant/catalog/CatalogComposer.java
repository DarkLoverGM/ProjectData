package vn.shopnova.assistant.catalog;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import vn.shopnova.assistant.catalog.AssistantText.ProductCategory;
import vn.shopnova.assistant.catalog.AssistantText.Topic;
import vn.shopnova.assistant.catalog.AssistantText.Turn;

/**
 * Dữ liệu catalog cho các công cụ của trợ lý AI, ghép từ nhiều service (API Composition — port từ
 * {@code AssistantCatalogService} của catalog-service v1, vốn JOIN trong 1 database):
 *
 * <ul>
 *   <li>product-service: tìm kiếm có chấm điểm + tra sản phẩm theo id/slug (chỉ bảng products);
 *   <li>category / brand / shop-service: tên để hiển thị và để dò tên khớp từ khóa ({@link RefData});
 *   <li>review-service: tóm tắt đánh giá; campaign-service: sự kiện đang diễn ra.
 * </ul>
 *
 * Mỗi hàm trả đúng JSON công cụ đưa cho Gemini như v1; sản phẩm đã tra cứu gom vào {@link Cards}.
 */
public class CatalogComposer {

  private static final Logger log = LoggerFactory.getLogger(CatalogComposer.class);

  static final String PLATFORM_SHOP_NAME = "ShopNova Mall";

  static final Pattern UUID_RE =
      Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", Pattern.CASE_INSENSITIVE);

  private final CatalogApis apis;
  private final RefData refData;

  public CatalogComposer(CatalogApis apis, RefData refData) {
    this.apis = apis;
    this.refData = refData;
  }

  // ------------------------------------------------------------------ rows

  /** Sản phẩm + tên danh mục / thương hiệu / shop đã ghép (như baseProductQuery bên NestJS). */
  record Item(ProductRow p, String categoryName, String brandName, String shopName, Double shopRating, UUID shopOwnerId) {

    static Item of(ProductRow p, Refs refs) {
      Refs.Category c = refs.category(p.categoryId());
      Refs.Brand b = refs.brand(p.brandId());
      Refs.Shop s = refs.shop(p.shopId());
      return new Item(
          p,
          c == null ? null : c.name(),
          b == null ? null : b.name(),
          s == null ? null : s.name(),
          s == null ? null : s.ratingAvg(),
          s == null ? null : s.ownerId());
    }
  }

  /** Thẻ sản phẩm hiển thị trong khung chat (AssistantProductCard). */
  static Map<String, Object> card(ProductRow p) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", p.id());
    m.put("slug", p.slug());
    m.put("name", p.name());
    m.put("price", Num.of(p.price()));
    m.put("salePrice", Num.of(p.salePrice()));
    m.put("thumbnailUrl", p.thumbnailUrl() != null ? p.thumbnailUrl() : p.firstImage());
    m.put("ratingAvg", Num.of(p.ratingAvg()));
    m.put("stock", p.stock());
    return m;
  }

  /** Các sản phẩm đã tra cứu trong 1 lần gọi (theo thứ tự gặp, không trùng). */
  public static final class Cards {
    private final Map<UUID, Map<String, Object>> byId = new LinkedHashMap<>();

    void add(ProductRow p) {
      byId.put(p.id(), card(p));
    }

    public List<Map<String, Object>> list() {
      return new ArrayList<>(byId.values());
    }
  }

  /** Kết quả công cụ + thẻ sản phẩm cần hiển thị: {@code {result, cards}}. */
  public record ToolResult(Object result, List<Map<String, Object>> cards) {
    static ToolResult of(Object result, Cards cards) {
      return new ToolResult(result, cards.list());
    }
  }

  static Map<String, Object> priceInfo(ProductRow p) {
    Map<String, Object> m = new LinkedHashMap<>();
    BigDecimal price = p.price();
    BigDecimal sale = p.salePrice();
    boolean discounted = sale != null && sale.compareTo(price) < 0;
    m.put("sellingPrice", Num.of(sale != null ? sale : price));
    // Chỉ trả giá gốc khi thực sự đang giảm để model không suy diễn sai
    m.put("originalPrice", discounted ? Num.of(price) : null);
    m.put("discountPercent", discountPercent(p));
    return m;
  }

  /** % giảm chỉ có nghĩa khi giá sale nhỏ hơn giá gốc */
  static long discountPercent(ProductRow p) {
    double price = p.price().doubleValue();
    if (p.salePrice() == null) return 0;
    double sale = p.salePrice().doubleValue();
    return sale < price && price > 0 ? Math.round((price - sale) / price * 100) : 0;
  }

  static String slice(String s, int max) {
    if (s == null) return "";
    return s.length() <= max ? s : s.substring(0, max);
  }

  private static Map<String, Object> error(String code) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("error", code);
    return m;
  }

  private static void putIf(Map<String, Object> m, String key, Object value) {
    if (value != null) m.put(key, value);
  }

  /** Sản phẩm đang bán theo id (UUID) hoặc slug, null nếu không có. */
  ProductRow findVisibleProduct(String idOrSlug) {
    boolean isId = UUID_RE.matcher(idOrSlug).matches();
    for (ProductRow p : apis.resolveProducts(List.of(idOrSlug))) {
      boolean same = isId ? p.id().toString().equalsIgnoreCase(idOrSlug) : idOrSlug.equals(p.slug());
      if (same && p.visible()) return p;
    }
    return null;
  }

  /** Sản phẩm đang bán theo id, giữ thứ tự của danh sách id. */
  private List<ProductRow> visibleByIds(List<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    Map<UUID, ProductRow> byId = new LinkedHashMap<>();
    for (ProductRow r : apis.resolveProducts(ids.stream().map(UUID::toString).toList())) {
      if (r.visible()) byId.put(r.id(), r);
    }
    List<ProductRow> out = new ArrayList<>();
    for (UUID id : ids) if (byId.containsKey(id)) out.add(byId.get(id));
    return out;
  }

  // ---------------------------------------------------------------- search

  /** Tham số của công cụ search_products (đọc lỏng như hàm str/num bên NestJS). */
  public record SearchArgs(
      String keyword,
      String categoryId,
      String brandId,
      Double minPrice,
      Double maxPrice,
      boolean inStockOnly,
      String sort,
      Double limit) {

    public static SearchArgs from(JsonNode a) {
      if (a == null || !a.isObject()) a = JsonNodeFactory.instance.objectNode();
      return new SearchArgs(
          Args.str(a.get("keyword")),
          Args.str(a.get("categoryId")),
          Args.str(a.get("brandId")),
          Args.num(a.get("minPrice")),
          Args.num(a.get("maxPrice")),
          a.has("inStockOnly") && a.get("inStockOnly").isBoolean() && a.get("inStockOnly").asBoolean(),
          a.has("sort") && a.get("sort").isString() ? a.get("sort").asString() : null,
          Args.num(a.get("limit")));
    }

    SearchArgs withKeyword(String k, Double lim) {
      return new SearchArgs(k, categoryId, brandId, minPrice, maxPrice, inStockOnly, sort, lim);
    }
  }

  private record SearchOutcome(boolean relaxable, Map<String, Object> result, List<ProductRow> rows) {}

  /** Công cụ search_products: {totalMatches, returned, items}. */
  public ToolResult searchProducts(SearchArgs args) {
    Cards cards = new Cards();
    return ToolResult.of(searchProducts(args, cards, refData.orEmpty()), cards);
  }

  Map<String, Object> searchProducts(SearchArgs args, Cards cards, Refs refs) {
    SearchOutcome strict = runSearch(args, true, refs);
    SearchOutcome chosen = strict;
    // Lọc theo tính năng quá chặt -> nới ra thay vì trả rỗng
    if (((Number) strict.result().get("totalMatches")).longValue() == 0 && strict.relaxable()) {
      chosen = runSearch(args, false, refs);
    }
    for (ProductRow p : chosen.rows()) cards.add(p);
    return chosen.result();
  }

  /**
   * Dựng truy vấn cho product-service (AssistantSearchQuery): mỗi từ khóa kèm regex PostgreSQL và danh sách id
   * danh mục / thương hiệu / shop có tên khớp từ đó (thay cho JOIN của v1).
   */
  static Map<String, Object> buildQuery(SearchArgs args, boolean strict, Refs refs) {
    int limit = (int) Math.floor(Math.min(Math.max(args.limit() != null ? args.limit() : 6, 1), 10));
    Map<String, Object> q = new LinkedHashMap<>();
    String keyword = args.keyword();
    List<String> words = keyword != null ? AssistantText.keywordTerms(keyword) : List.of();
    if (!words.isEmpty()) {
      // Có loại sản phẩm + tính năng ("tai nghe chống ồn"): phải khớp ít nhất 1 từ của tính năng
      Set<String> nounWords = new HashSet<>();
      for (String n : AssistantText.productNouns(keyword)) nounWords.addAll(List.of(n.split(" ")));
      List<Map<String, Object>> terms = new ArrayList<>();
      for (String w : words) {
        Pattern jp = AssistantText.javaWordPattern(w);
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("pattern", AssistantText.wordPattern(w));
        t.put("accented", AssistantText.isAccented(w));
        t.put("categoryIds", refs.categories().stream().filter(c -> AssistantText.nameMatches(c.name(), w, jp))
            .map(Refs.Category::id).toList());
        t.put("brandIds", refs.brands().stream().filter(b -> AssistantText.nameMatches(b.name(), w, jp))
            .map(Refs.Brand::id).toList());
        t.put("shopIds", refs.shops().stream().filter(s -> AssistantText.nameMatches(s.name(), w, jp))
            .map(Refs.Shop::id).toList());
        // Mã thông số (i9, m3, s25…) phải có mặt: tránh "chip i9" ra MacBook chip M3
        boolean spec = AssistantText.isSpecCode(w);
        t.put("required", spec);
        t.put("feature", strict && !nounWords.isEmpty() && !nounWords.contains(w) && !spec);
        terms.add(t);
      }
      q.put("terms", terms);
    }

    String categoryId = args.categoryId();
    if (categoryId != null && UUID_RE.matcher(categoryId).matches()) {
      // Bao gồm cả danh mục con trực tiếp
      UUID id = UUID.fromString(categoryId);
      List<UUID> ids = new ArrayList<>();
      ids.add(id);
      for (Refs.Category c : refs.categories()) if (id.equals(c.parentId())) ids.add(c.id());
      q.put("categoryIds", ids);
    } else if (categoryId != null) {
      // Model đôi khi truyền tên danh mục thay vì ID
      String needle = categoryId.toLowerCase(Locale.ROOT);
      q.put(
          "categoryIds",
          refs.categories().stream()
              .filter(c -> c.name() != null && c.name().toLowerCase(Locale.ROOT).contains(needle))
              .map(Refs.Category::id)
              .toList());
    }
    String brandId = args.brandId();
    if (brandId != null && UUID_RE.matcher(brandId).matches()) q.put("brandId", brandId);
    if (args.minPrice() != null) q.put("minPrice", BigDecimal.valueOf(args.minPrice()));
    if (args.maxPrice() != null) q.put("maxPrice", BigDecimal.valueOf(args.maxPrice()));
    q.put("inStockOnly", args.inStockOnly());
    putIf(q, "sort", args.sort());
    q.put("limit", limit);
    return q;
  }

  private SearchOutcome runSearch(SearchArgs args, boolean strict, Refs refs) {
    Map<String, Object> query = buildQuery(args, strict, refs);
    boolean usedFeatureFilter = false;
    if (query.get("terms") instanceof List<?> terms) {
      for (Object t : terms) if (Boolean.TRUE.equals(((Map<?, ?>) t).get("feature"))) usedFeatureFilter = true;
    }
    CatalogApis.SearchPage page = apis.searchProducts(query);
    List<ProductRow> items = page.items();
    Map<UUID, JsonNode> highlights = reviewHighlights(items.stream().map(ProductRow::id).toList());

    List<Map<String, Object>> out = new ArrayList<>();
    for (ProductRow p : items) {
      Item it = Item.of(p, refs);
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", p.id());
      m.put("slug", p.slug());
      m.put("name", p.name());
      m.putAll(priceInfo(p));
      m.put("stock", p.stock());
      m.put("soldCount", p.soldCount());
      m.put("ratingAvg", Num.of(p.ratingAvg()));
      m.put("reviewCount", p.reviewCount());
      m.put("category", it.categoryName());
      m.put("brand", it.brandName());
      m.put("shop", p.shopId() != null && it.shopName() != null ? it.shopName() : PLATFORM_SHOP_NAME);
      m.put("shortDescription", slice(p.description(), 200));
      m.put("reviewHighlights", highlights.get(p.id()));
      out.add(m);
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("totalMatches", page.total());
    result.put("returned", items.size());
    result.put("items", out);
    return new SearchOutcome(usedFeatureFilter, result, items);
  }

  /**
   * Tóm tắt đánh giá (1 khen, 1 chê gần nhất) cho nhiều sản phẩm trong 1 lời gọi review-service; lỗi → không
   * có tóm tắt (null), kết quả tìm kiếm vẫn trả về.
   */
  private Map<UUID, JsonNode> reviewHighlights(List<UUID> productIds) {
    Map<UUID, JsonNode> map = new LinkedHashMap<>();
    if (productIds.isEmpty()) return map;
    try {
      JsonNode res = apis.reviewHighlights(productIds);
      if (res != null) {
        for (UUID id : productIds) {
          JsonNode h = res.get(id.toString());
          if (h != null && !h.isNull()) map.put(id, h);
        }
      }
    } catch (RuntimeException e) {
      log.warn("Không lấy được tóm tắt đánh giá: {}", e.getMessage());
    }
    return map;
  }

  // --------------------------------------------------------------- prefetch

  private static final String COMPARE_CONTEXT =
      "Câu hỏi tiếp nối về %s: khách muốn so sánh/chọn trong CÁC MẪU BẠN VỪA GỢI Ý (previouslySuggested). Chỉ trả lời dựa trên các mẫu này; thông tin nào mô tả không có (VD cân nặng) thì nói rõ là chưa có dữ liệu, không đoán. Chỉ gọi search_products nếu khách muốn xem thêm mẫu khác.";

  private static final String FOLLOW_UP_CONTEXT =
      "Câu hỏi tiếp nối: khách đang hỏi về %s (theo các tin nhắn trước), các cụm như \"có màn hình/camera…\" là thuộc tính chứ không phải loại sản phẩm khác. Nếu khách hỏi \"con nào …nhất/hơn\" thì ưu tiên so sánh trong previouslySuggested (các mẫu bạn vừa gợi ý); kết quả tìm mới chỉ để bổ sung.";

  /**
   * Tra cứu sẵn theo câu hỏi của khách (từ khóa + khoảng giá) để model có thể trả lời ngay trong 1
   * lượt. Kết quả null = không có gì để tra cứu sẵn (câu hỏi chính sách...).
   */
  public ToolResult prefetch(String question, List<Turn> history) {
    Cards cards = new Cards();
    return ToolResult.of(prefetch(question, history, cards), cards);
  }

  private Map<String, Object> prefetch(String question, List<Turn> history, Cards cards) {
    AssistantText.PriceRange price = AssistantText.parsePriceRange(question);
    AssistantText.SortHint hint = AssistantText.parseSortHint(price.rest());
    String sort = hint.sort();
    String rest = hint.rest();
    List<String> nouns = AssistantText.productNouns(rest);
    Refs refs = refData.orEmpty();

    // Câu hỏi tiếp nối ("có những con nào có màn hình full hd không?") -> giữ loại sản phẩm đang bàn
    Topic topic = AssistantText.conversationTopic(rest, nouns, history, ids -> categoriesOf(ids, refs));
    if (topic != null) nouns = topic.noun() != null ? List.of(topic.noun()) : List.of();
    List<Map<String, Object>> previouslySuggested = null;
    if (topic != null) {
      // Giữ khoảng giá khách nêu ở câu trước ("tầm 30 triệu") nếu câu này không nói lại
      if (price.minPrice() == null && price.maxPrice() == null) {
        for (int i = history.size() - 1; i >= 0; i--) {
          Turn t = history.get(i);
          if (!"user".equals(t.role())) continue;
          AssistantText.PriceRange prev = AssistantText.parsePriceRange(t.text() == null ? "" : t.text());
          if (prev.minPrice() != null || prev.maxPrice() != null) {
            price = new AssistantText.PriceRange(prev.minPrice(), prev.maxPrice(), price.rest());
            break;
          }
        }
      }
      previouslySuggested = lastSuggested(history, cards);
      // So sánh trong các mẫu vừa gợi ý -> không tìm mới (tìm mới sẽ mất tiêu chí cũ như "chống ồn", "gaming")
      if (previouslySuggested != null
          && !previouslySuggested.isEmpty()
          && AssistantText.COMPARE_RE.matcher(rest).find()) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("context", String.format(COMPARE_CONTEXT, topic.label()));
        out.put("previouslySuggested", previouslySuggested);
        return out;
      }
    }

    String keyword =
        String.join(
            " ",
            AssistantText.keywordTerms(topic != null && topic.noun() != null ? topic.noun() + " " + rest : rest));
    // Không có từ khóa lẫn tiêu chí sắp xếp -> nhiều khả năng là câu hỏi chính sách
    if (keyword.isEmpty() && sort == null) return null;
    Map<String, Object> query = new LinkedHashMap<>();
    putIf(query, "keyword", keyword.isEmpty() ? null : keyword);
    putIf(query, "categoryId", topic == null ? null : topic.categoryId());
    putIf(query, "minPrice", price.minPrice());
    putIf(query, "maxPrice", price.maxPrice());
    putIf(query, "sort", sort);
    SearchArgs base =
        new SearchArgs(
            keyword.isEmpty() ? null : keyword,
            topic == null || topic.categoryId() == null ? null : topic.categoryId().toString(),
            null,
            price.minPrice() == null ? null : price.minPrice().doubleValue(),
            price.maxPrice() == null ? null : price.maxPrice().doubleValue(),
            false,
            sort,
            null);
    String context = topic != null ? String.format(FOLLOW_UP_CONTEXT, topic.label()) : null;

    // Câu hỏi nhiều loại sản phẩm -> tìm riêng từng loại để loại nào cũng có kết quả
    if (nouns.size() >= 2) {
      List<Map<String, Object>> groups = new ArrayList<>();
      for (String noun : nouns) {
        Map<String, Object> r = searchProducts(base.withKeyword(noun, 4.0), cards, refs);
        List<?> items = (List<?>) r.get("items");
        if (items.isEmpty()) continue;
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("keyword", noun);
        g.put("items", items);
        groups.add(g);
      }
      Map<String, Object> q = new LinkedHashMap<>(query);
      q.put("keyword", String.join(" | ", nouns));
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("query", reorderKeywordFirst(q));
      out.put("groups", groups);
      return out;
    }

    Map<String, Object> res = searchProducts(base.withKeyword(base.keyword(), 8.0), cards, refs);
    if (((Number) res.get("returned")).intValue() == 0 && context == null) return null;
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("query", query);
    putIf(out, "context", context);
    putIf(out, "previouslySuggested", previouslySuggested);
    out.putAll(res);
    return out;
  }

  private static Map<String, Object> reorderKeywordFirst(Map<String, Object> q) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("keyword", q.get("keyword"));
    q.forEach(
        (k, v) -> {
          if (!k.equals("keyword")) out.put(k, v);
        });
    return out;
  }

  /** Danh mục (chưa xóa mềm) của các sản phẩm (kể cả đang ẩn, trừ đã xóa mềm) — cho conversationTopic. */
  List<ProductCategory> categoriesOf(List<UUID> ids, Refs refs) {
    if (ids.isEmpty()) return List.of();
    List<ProductCategory> out = new ArrayList<>();
    for (ProductRow p : apis.resolveProducts(ids.stream().map(UUID::toString).toList())) {
      Refs.Category c = refs.category(p.categoryId());
      out.add(new ProductCategory(p.id(), c == null ? null : c.id(), c == null ? null : c.name()));
    }
    return out;
  }

  /** Các sản phẩm trợ lý gợi ý ở lượt gần nhất (bản rút gọn) */
  private List<Map<String, Object>> lastSuggested(List<Turn> history, Cards cards) {
    Turn turn = null;
    for (int i = history.size() - 1; i >= 0; i--) {
      Turn t = history.get(i);
      if ("model".equals(t.role()) && t.productIds() != null && !t.productIds().isEmpty()) {
        turn = t;
        break;
      }
    }
    if (turn == null) return null;
    List<UUID> ids = turn.productIds().stream().filter(Objects::nonNull).limit(6).toList();
    List<Map<String, Object>> out = new ArrayList<>();
    for (ProductRow p : visibleByIds(ids)) {
      cards.add(p);
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", p.id());
      m.put("name", p.name());
      m.putAll(priceInfo(p));
      m.put("stock", p.stock());
      m.put("ratingAvg", Num.of(p.ratingAvg()));
      m.put("description", slice(p.description(), 600));
      out.add(m);
    }
    return out;
  }

  // ------------------------------------------------------- detail & reviews

  /** Công cụ get_product_detail. */
  public ToolResult productDetail(String idOrSlug) {
    Cards cards = new Cards();
    String key = Args.trimToNull(idOrSlug);
    if (key == null) return ToolResult.of(error("idOrSlug is required"), cards);
    ProductRow p = findVisibleProduct(key);
    if (p == null) return ToolResult.of(error("NOT_FOUND"), cards);
    cards.add(p);
    Item it = Item.of(p, refData.orEmpty());

    List<Map<String, Object>> campaigns = new ArrayList<>();
    try {
      JsonNode list = apis.campaignsOfProduct(p.id());
      if (list != null) {
        for (JsonNode c : list) {
          Map<String, Object> m = new LinkedHashMap<>();
          m.put("name", c.path("name").asString(null));
          m.put("endDate", c.path("endDate").asString(null));
          m.put("campaignPrice", Num.of(decimal(c.get("campaignPrice"))));
          campaigns.add(m);
        }
      }
    } catch (RuntimeException e) {
      log.warn("Không lấy được sự kiện của sản phẩm {}: {}", p.id(), e.getMessage());
    }

    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", p.id());
    m.put("slug", p.slug());
    m.put("sku", p.sku());
    m.put("name", p.name());
    m.put("description", slice(p.description(), 2500));
    m.putAll(priceInfo(p));
    m.put("stock", p.stock());
    m.put("inStock", p.stock() > 0);
    m.put("soldCount", p.soldCount());
    m.put("ratingAvg", Num.of(p.ratingAvg()));
    m.put("reviewCount", p.reviewCount());
    m.put("category", it.categoryName());
    m.put("brand", it.brandName());
    Map<String, Object> soldBy = new LinkedHashMap<>();
    if (p.shopId() != null && it.shopName() != null) {
      soldBy.put("type", "C2C shop");
      soldBy.put("name", it.shopName());
      soldBy.put("rating", it.shopRating() == null ? null : Num.of(it.shopRating()));
    } else {
      soldBy.put("type", "Sàn bán trực tiếp");
      soldBy.put("name", PLATFORM_SHOP_NAME);
    }
    m.put("soldBy", soldBy);
    m.put("activeCampaigns", campaigns);
    return ToolResult.of(m, cards);
  }

  /** Công cụ get_product_reviews. */
  public ToolResult productReviews(String idOrSlug) {
    Cards cards = new Cards();
    String key = Args.trimToNull(idOrSlug);
    if (key == null) return ToolResult.of(error("idOrSlug is required"), cards);
    ProductRow p = findVisibleProduct(key);
    if (p == null) return ToolResult.of(error("NOT_FOUND"), cards);
    cards.add(p);

    JsonNode s = apis.reviewSummary(p.id());
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("product", p.name());
    m.put("ratingAvg", Num.of(p.ratingAvg()));
    m.put("ratedCount", s.path("ratedCount").asInt());
    int commentCount = s.path("commentCount").asInt();
    m.put("commentCount", commentCount);
    m.put("distribution", s.get("distribution"));
    m.put("recent", s.get("recent"));
    m.put("negative", s.get("negative"));
    if (commentCount == 0) m.put("note", "Sản phẩm chưa có đánh giá nào. Không được bịa nội dung đánh giá.");
    return ToolResult.of(m, cards);
  }

  // ------------------------------------------------------ categories/brands

  /** Công cụ list_categories_and_brands (tối đa 200 danh mục, 200 thương hiệu, theo tên). */
  public Map<String, Object> categoriesAndBrands() {
    Refs refs = refData.get();
    List<Refs.Category> cats = refs.categories().stream().limit(200).toList();
    List<Map<String, Object>> brands = new ArrayList<>();
    for (Refs.Brand b : refs.brands().stream().limit(200).toList()) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", b.id());
      m.put("name", b.name());
      brands.add(m);
    }
    List<Map<String, Object>> roots = new ArrayList<>();
    for (Refs.Category r : cats) {
      if (r.parentId() != null) continue;
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", r.id());
      m.put("name", r.name());
      List<Map<String, Object>> children = new ArrayList<>();
      for (Refs.Category c : cats) {
        if (r.id().equals(c.parentId())) {
          Map<String, Object> ch = new LinkedHashMap<>();
          ch.put("id", c.id());
          ch.put("name", c.name());
          children.add(ch);
        }
      }
      m.put("children", children);
      roots.add(m);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("categories", roots);
    out.put("brands", brands);
    return out;
  }

  // ------------------------------------------------------------------ shops

  private static final Map<String, String> STATUS_MEANING =
      Map.of(
          "approved", "Đã được sàn xác minh giấy tờ, đang hoạt động",
          "pending", "Đang chờ sàn duyệt, chưa được bán",
          "suspended", "Bị đình chỉ do vi phạm (điểm phạt cao)");

  /** Công cụ get_shop_info. */
  public ToolResult shopInfo(String rawName) {
    Cards cards = new Cards();
    String name = Args.trimToNull(rawName);
    if (name == null) {
      // shop-service trả sẵn theo điểm giảm dần
      List<Map<String, Object>> list = new ArrayList<>();
      for (Refs.Shop s : refData.get().shops()) {
        if (!"approved".equals(s.status())) continue;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", s.name());
        m.put("rating", Num.of(s.ratingAvg()));
        list.add(m);
        if (list.size() >= 20) break;
      }
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("platformSeller", PLATFORM_SHOP_NAME + " (sàn bán trực tiếp)");
      out.put("shops", list);
      return ToolResult.of(out, cards);
    }

    JsonNode shop = apis.shopInfo(name);
    if (shop == null) return ToolResult.of(error("NOT_FOUND"), cards);
    Map<String, Object> query = new LinkedHashMap<>();
    query.put("shopId", shop.path("id").asString());
    query.put("limit", 6);
    CatalogApis.SearchPage top = apis.searchProducts(query);
    for (ProductRow p : top.items()) cards.add(p);

    String status = shop.path("status").asString(null);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("name", shop.path("name").asString(null));
    out.put("description", shop.path("description").asString(null));
    out.put("status", status);
    out.put("statusMeaning", status == null ? null : STATUS_MEANING.get(status));
    out.put("rating", Num.of(shop.path("ratingAvg").asDouble()));
    out.put("penaltyPoints", shop.path("penaltyPoints").asInt());
    out.put("joinedAt", shop.path("createdAt").asString(null));
    out.put("productCount", top.total());
    List<Map<String, Object>> topOut = new ArrayList<>();
    for (ProductRow p : top.items()) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("name", p.name());
      m.put("slug", p.slug());
      m.putAll(priceInfo(p));
      m.put("soldCount", p.soldCount());
      topOut.add(m);
    }
    out.put("topProducts", topOut);
    out.put(
        "buyerProtection",
        "Mọi đơn của shop C2C đều qua Escrow: tiền chỉ chuyển cho shop khi giao hàng thành công.");
    return ToolResult.of(out, cards);
  }

  /** Shop đã duyệt đầu tiên có tên chứa {@code name} (propose_action contact_seller), null nếu không có. */
  public JsonNode shopToContact(String name) {
    return apis.shopContact(name);
  }

  // ------------------------------------------------------------- campaigns

  /** Công cụ list_active_campaigns. */
  public ToolResult activeCampaigns() {
    Cards cards = new Cards();
    JsonNode overview = apis.campaigns();
    List<String> productIds = new ArrayList<>();
    for (JsonNode c : overview.path("active")) {
      for (JsonNode cp : c.path("products")) productIds.add(cp.path("productId").asString());
    }
    // Sản phẩm chưa xóa mềm và đang bật (như LEFT JOIN products ... deletedAt IS NULL + isActive của v1)
    Map<String, ProductRow> products = new LinkedHashMap<>();
    if (!productIds.isEmpty()) {
      for (ProductRow p : apis.resolveProducts(productIds.stream().distinct().toList())) {
        products.put(p.id().toString(), p);
      }
    }
    List<Map<String, Object>> active = new ArrayList<>();
    for (JsonNode c : overview.path("active")) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("name", c.path("name").asString(null));
      m.put("description", c.path("description").asString(null));
      m.put("startDate", c.path("startDate").asString(null));
      m.put("endDate", c.path("endDate").asString(null));
      m.put("minDiscountPercent", c.path("minDiscountPercent").asInt());
      List<Map<String, Object>> items = new ArrayList<>();
      for (JsonNode cp : c.path("products")) {
        ProductRow p = products.get(cp.path("productId").asString());
        if (p == null || !p.isActive()) continue;
        cards.add(p);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", p.name());
        item.put("slug", p.slug());
        item.put("normalPrice", Num.of(p.effectivePrice()));
        item.put("campaignPrice", Num.of(decimal(cp.get("campaignPrice"))));
        items.add(item);
      }
      m.put("products", items);
      active.add(m);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("active", active);
    out.put("upcoming", overview.path("upcoming"));
    return ToolResult.of(out, cards);
  }

  private static BigDecimal decimal(JsonNode n) {
    if (n == null || n.isNull()) return null;
    return n.isNumber() ? n.decimalValue() : new BigDecimal(n.asString());
  }

  // ------------------------------------------------------------- resolve

  /**
   * Sản phẩm (chưa xóa mềm, kể cả đang ẩn) theo id hoặc slug — cho estimate_checkout và
   * propose_action (add_to_cart / contact_seller). {@code visible} = đang bán (isActive + approved).
   * Tên / chủ shop lấy từ shop-service (lỗi → null).
   */
  public List<Map<String, Object>> resolve(List<String> keys) {
    List<ProductRow> rows = apis.resolveProducts(keys);
    Refs refs = rows.stream().anyMatch(p -> p.shopId() != null) ? refData.orEmpty() : Refs.EMPTY;
    List<Map<String, Object>> out = new ArrayList<>();
    for (ProductRow p : rows) {
      Item it = Item.of(p, refs);
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", p.id());
      m.put("slug", p.slug());
      m.put("name", p.name());
      m.put("sellingPrice", Num.of(p.salePrice() != null ? p.salePrice() : p.price()));
      m.put("stock", p.stock());
      m.put("visible", p.visible());
      m.put("shopId", p.shopId());
      m.put("shopName", it.shopName());
      m.put("shopOwnerId", it.shopOwnerId());
      m.put("card", card(p));
      out.add(m);
    }
    return out;
  }
}
