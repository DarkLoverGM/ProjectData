package vn.shopnova.assistant.tools;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.assistant.catalog.AssistantText;
import vn.shopnova.assistant.catalog.CatalogComposer;
import vn.shopnova.assistant.catalog.RefData;
import vn.shopnova.assistant.catalog.Refs;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

/**
 * Nguồn dữ liệu của các công cụ (CONTRACTS.md §3 — "cho assistant-service"). Trả đúng JSON như v1 để
 * {@link AssistantTools} không phải đổi. Ở v2 dữ liệu nằm rải ở 13 service nên đây là lớp
 * <b>API Composition</b>: catalog ghép ở {@link CatalogComposer}; đơn hàng (order) + tên shop (shop),
 * khiếu nại (complaint) + mã đơn (order) ghép tại đây; mã giảm giá (coupon), giỏ hàng (cart) gọi thẳng.
 */
public class Backends {

  private static final Logger log = LoggerFactory.getLogger(Backends.class);

  static final String ORDER = "order-service";
  static final String COUPON = "coupon-service";
  static final String CART = "cart-service";
  static final String COMPLAINT = "complaint-service";
  static final String PLATFORM_SHOP_NAME = "ShopNova Mall";

  private final InternalClient internal;
  private final CatalogComposer catalog;
  private final RefData refData;
  private final ObjectMapper mapper;

  public Backends(InternalClient internal, CatalogComposer catalog, RefData refData, ObjectMapper mapper) {
    this.internal = internal;
    this.catalog = catalog;
    this.refData = refData;
    this.mapper = mapper;
  }

  private JsonNode tree(Object value) {
    return mapper.valueToTree(value);
  }

  // ----------------------------------------------------------------- catalog

  /** {result, cards} */
  public JsonNode searchProducts(JsonNode args) {
    return tree(catalog.searchProducts(CatalogComposer.SearchArgs.from(args)));
  }

  /** {result, cards}; history = [{role, text, productIds}] (các tin TRƯỚC tin hiện tại, ≤ 20) */
  public JsonNode prefetch(String question, List<Map<String, Object>> history) {
    List<AssistantText.Turn> turns = new ArrayList<>();
    for (Map<String, Object> t : history.size() > 20 ? history.subList(history.size() - 20, history.size()) : history) {
      List<UUID> ids = new ArrayList<>();
      if (t.get("productIds") instanceof List<?> list) {
        for (Object o : list) {
          if (o == null) continue;
          try {
            ids.add(UUID.fromString(o.toString()));
          } catch (IllegalArgumentException ignored) {
            // id không hợp lệ (đã được validate ở controller) -> bỏ qua
          }
          if (ids.size() >= 10) break;
        }
      }
      turns.add(new AssistantText.Turn((String) t.get("role"), (String) t.get("text"), ids));
    }
    return tree(catalog.prefetch(question, turns));
  }

  public JsonNode productDetail(String idOrSlug) {
    return tree(catalog.productDetail(idOrSlug));
  }

  public JsonNode productReviews(String idOrSlug) {
    return tree(catalog.productReviews(idOrSlug));
  }

  public JsonNode categoriesAndBrands() {
    return tree(catalog.categoriesAndBrands());
  }

  public JsonNode shopInfo(String name) {
    return tree(catalog.shopInfo(name));
  }

  /** Shop đã duyệt theo tên {id, name, ownerId}; null nếu không có. */
  public JsonNode shopToContact(String name) {
    return catalog.shopToContact(name);
  }

  public JsonNode campaigns() {
    return tree(catalog.activeCampaigns());
  }

  /** Sản phẩm theo id/slug: [{id, slug, name, sellingPrice, stock, visible, shopId, shopName, shopOwnerId, card}] */
  public JsonNode resolveProducts(List<String> keys) {
    return tree(catalog.resolve(keys));
  }

  // ------------------------------------------------------------------ coupon

  public JsonNode activeCoupons(String userId, Double orderAmount) {
    return internal
        .service(COUPON)
        .call(
            c ->
                c.get()
                    .uri(
                        b -> {
                          b.path("/internal/assistant/coupons");
                          if (userId != null) b.queryParam("userId", userId);
                          if (orderAmount != null) b.queryParam("orderAmount", orderAmount);
                          return b.build();
                        })
                    .retrieve()
                    .body(JsonNode.class));
  }

  /** [{code, valid, discountAmount, reason?}] — codes rỗng = mọi mã đang hiệu lực. */
  public JsonNode evaluateCoupons(List<String> codes, double orderAmount, String userId) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("codes", codes);
    body.put("orderAmount", BigDecimal.valueOf(orderAmount));
    body.put("userId", userId);
    return internal.service(COUPON).post("/internal/assistant/coupons/evaluate", body, JsonNode.class);
  }

  // ------------------------------------------------------------------- order

  /** {totalOrders, items} — mỗi đơn có "shop" = tên shop (shop-service; lỗi → null). */
  public JsonNode myOrders(String userId, String status, int limit) {
    JsonNode res =
        internal
            .service(ORDER)
            .call(
                c ->
                    c.get()
                        .uri(
                            b -> {
                              b.path("/internal/assistant/orders")
                                  .queryParam("userId", userId)
                                  .queryParam("limit", limit);
                              if (status != null) b.queryParam("status", "{s}");
                              return status != null ? b.build(status) : b.build();
                            })
                        .retrieve()
                        .body(JsonNode.class));
    if (res instanceof ObjectNode obj && res.get("items") instanceof ArrayNode items) {
      obj.set("items", withShopNames(items));
    }
    return res;
  }

  /** Tóm tắt đơn (kèm id) của user theo mã; null nếu không có. */
  public JsonNode orderByCode(String userId, String code) {
    JsonNode o;
    try {
      o =
          internal
              .service(ORDER)
              .call(
                  c ->
                      c.get()
                          .uri(
                              b ->
                                  b.path("/internal/assistant/orders/by-code")
                                      .queryParam("userId", userId)
                                      .queryParam("code", "{c}")
                                      .build(code))
                          .retrieve()
                          .body(JsonNode.class));
    } catch (ApiException e) {
      if (e.status() == HttpStatus.NOT_FOUND) return null;
      throw e;
    }
    if (o == null) return null;
    ArrayNode one = mapper.createArrayNode();
    one.add(o);
    return withShopNames(one).get(0);
  }

  /** Đổi "shopId" của tóm tắt đơn thành "shop" (tên shop, giữ vị trí khóa); null shopId = đơn của Sàn. */
  ArrayNode withShopNames(ArrayNode orders) {
    boolean needShops = false;
    for (JsonNode o : orders) if (o.hasNonNull("shopId")) needShops = true;
    Refs refs = needShops ? refData.orEmpty() : Refs.EMPTY;
    ArrayNode out = mapper.createArrayNode();
    for (JsonNode o : orders) {
      if (!(o instanceof ObjectNode src) || !src.has("shopId")) {
        out.add(o);
        continue;
      }
      ObjectNode dst = mapper.createObjectNode();
      for (Map.Entry<String, JsonNode> e : src.properties()) {
        if (!e.getKey().equals("shopId")) {
          dst.set(e.getKey(), e.getValue());
          continue;
        }
        JsonNode sid = e.getValue();
        if (sid == null || sid.isNull()) {
          dst.put("shop", PLATFORM_SHOP_NAME);
        } else {
          Refs.Shop shop = refs.shop(parseUuid(sid.asString()));
          if (shop != null) dst.put("shop", shop.name());
          else dst.putNull("shop");
        }
      }
      out.add(dst);
    }
    return out;
  }

  private static UUID parseUuid(String s) {
    try {
      return UUID.fromString(s);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  // ------------------------------------------------------------ cart/complaint

  /** Giỏ hàng đã hydrate [{productId, name, slug, price, image, stock, quantity}] */
  public JsonNode cart(String userId) {
    return internal.service(CART).get("/internal/assistant/cart/{userId}", JsonNode.class, userId);
  }

  /** {items: [{subject, orderCode, status, createdAt, staffReply, repliedAt}]} — mã đơn từ order-service (lỗi → null). */
  public JsonNode myComplaints(String userId) {
    JsonNode res =
        internal
            .service(COMPLAINT)
            .call(
                c ->
                    c.get()
                        .uri(b -> b.path("/internal/assistant/complaints").queryParam("userId", userId).build())
                        .retrieve()
                        .body(JsonNode.class));
    Set<String> orderIds = new LinkedHashSet<>();
    for (JsonNode c : res.path("items")) if (c.hasNonNull("orderId")) orderIds.add(c.get("orderId").asString());
    Map<String, String> codes = new LinkedHashMap<>();
    if (!orderIds.isEmpty()) {
      try {
        JsonNode list =
            internal
                .service(ORDER)
                .post("/internal/assistant/orders/codes", Map.of("ids", List.copyOf(orderIds)), JsonNode.class);
        for (JsonNode o : list) codes.put(o.path("id").asString(), o.path("orderCode").asString(null));
      } catch (RuntimeException e) {
        log.warn("Không lấy được mã đơn cho khiếu nại: {}", e.getMessage());
      }
    }
    ArrayNode items = mapper.createArrayNode();
    for (JsonNode c : res.path("items")) {
      ObjectNode m = mapper.createObjectNode();
      m.set("subject", c.get("subject"));
      String orderId = c.hasNonNull("orderId") ? c.get("orderId").asString() : null;
      if (orderId != null && codes.get(orderId) != null) m.put("orderCode", codes.get(orderId));
      else m.putNull("orderCode");
      m.set("status", c.get("status"));
      m.set("createdAt", c.get("createdAt"));
      m.set("staffReply", c.get("staffReply"));
      m.set("repliedAt", c.get("repliedAt"));
      items.add(m);
    }
    ObjectNode out = mapper.createObjectNode();
    out.set("items", items);
    return out;
  }
}
