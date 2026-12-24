package vn.shopnova.assistant.tools;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.assistant.chat.AssistantToolExecutor;
import vn.shopnova.assistant.chat.ChatMessage;
import vn.shopnova.assistant.chat.ChatText;
import vn.shopnova.assistant.chat.ProductCard;
import vn.shopnova.assistant.chat.ToolContext;

/**
 * Các "công cụ" mà trợ lý AI được phép gọi (port từ {@code assistant.tools.ts}). Chỉ đọc dữ liệu,
 * không thay đổi gì; dữ liệu nằm ở service sở hữu và được lấy qua {@link Backends}. Dữ liệu cá nhân
 * (đơn hàng, giỏ hàng, khiếu nại) luôn giới hạn theo userId của người đang đăng nhập.
 */
public class AssistantTools implements AssistantToolExecutor {

  /** Phí ship & ngưỡng freeship — giữ đồng bộ với order-service (OrderPricing) */
  static final double FREE_SHIP_THRESHOLD = 500_000;
  static final double SHIPPING_FEE = 30_000;
  static final String PLATFORM_SHOP_NAME = "ShopNova Mall";

  private static final Pattern UUID_RE =
      Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", Pattern.CASE_INSENSITIVE);

  private static final Set<String> NEED_LOGIN =
      Set.of("get_my_cart", "get_my_orders", "get_order_by_code", "get_my_complaints");

  private final Backends api;
  private final ObjectMapper mapper;

  public AssistantTools(Backends api, ObjectMapper mapper) {
    this.api = api;
    this.mapper = mapper;
  }

  // ------------------------------------------------------------------ helpers

  static String str(JsonNode v) {
    if (v == null || !v.isString()) return null;
    String t = v.asString().trim();
    return t.isEmpty() ? null : t;
  }

  static Double num(JsonNode v) {
    if (v == null) return null;
    double d;
    if (v.isNumber()) {
      d = v.asDouble();
    } else if (v.isString()) {
      String t = v.asString().trim();
      try {
        d = t.isEmpty() ? 0 : Double.parseDouble(t);
      } catch (NumberFormatException e) {
        return null;
      }
    } else {
      return null;
    }
    return Double.isFinite(d) ? d : null;
  }

  private static Map<String, Object> error(String code) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("error", code);
    return m;
  }

  private static Map<String, Object> error(String code, String key, Object value) {
    Map<String, Object> m = error(code);
    m.put(key, value);
    return m;
  }

  private static String slice(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }

  private ProductCard card(JsonNode node) {
    return mapper.treeToValue(node, ProductCard.class);
  }

  /** Bóc {result, cards}: gom thẻ sản phẩm vào ctx, trả result cho model. */
  private JsonNode unwrap(JsonNode res, ToolContext ctx) {
    if (res == null) throw new IllegalStateException("Phản hồi rỗng từ service nội bộ");
    for (JsonNode c : res.path("cards")) ctx.collect(card(c));
    return res.get("result");
  }

  // ------------------------------------------------------------------ execute

  @Override
  public Object execute(String name, ObjectNode args, ToolContext ctx) {
    if (NEED_LOGIN.contains(name) && ctx.userId() == null) return error("NOT_LOGGED_IN");
    String userId = ctx.userId();
    return switch (name) {
      case "search_products" -> unwrap(api.searchProducts(args), ctx);
      case "get_product_detail", "get_product_reviews" -> {
        String key = str(args.get("idOrSlug"));
        if (key == null) yield error("idOrSlug is required");
        yield unwrap(
            name.equals("get_product_detail") ? api.productDetail(key) : api.productReviews(key), ctx);
      }
      case "list_categories_and_brands", "list_categories" -> api.categoriesAndBrands();
      case "get_shop_info" -> unwrap(api.shopInfo(str(args.get("name"))), ctx);
      case "list_active_campaigns" -> unwrap(api.campaigns(), ctx);
      case "list_active_coupons" -> api.activeCoupons(userId, num(args.get("orderAmount")));
      case "estimate_checkout" -> estimateCheckout(args, ctx);
      case "get_my_cart" -> getMyCart(userId);
      case "get_my_orders" -> {
        Double l = num(args.get("limit"));
        int limit = (int) Math.floor(Math.min(Math.max(l != null ? l : 5, 1), 10));
        yield api.myOrders(userId, str(args.get("status")), limit);
      }
      case "get_order_by_code" -> {
        String code = str(args.get("orderCode"));
        if (code == null) yield error("orderCode is required");
        JsonNode o = api.orderByCode(userId, code);
        if (o == null) yield error("NOT_FOUND");
        if (o instanceof ObjectNode obj) obj.remove("id");
        yield o;
      }
      case "get_my_complaints" -> api.myComplaints(userId);
      case "propose_action" -> proposeAction(args, ctx);
      default -> error("Unknown function " + name);
    };
  }

  @Override
  public JsonNode prefetch(String question, ToolContext ctx, List<ChatMessage> history) {
    List<Map<String, Object>> turns = new ArrayList<>();
    for (ChatMessage m : history) {
      Map<String, Object> t = new LinkedHashMap<>();
      t.put("role", m.role());
      t.put("text", m.text());
      t.put("productIds", m.productIds());
      turns.add(t);
    }
    JsonNode res = api.prefetch(question, turns);
    if (res == null) return null;
    for (JsonNode c : res.path("cards")) ctx.collect(card(c));
    JsonNode result = res.get("result");
    return result == null || result.isNull() ? null : result;
  }

  // ----------------------------------------------------------------- checkout

  private record Wanted(String key, int quantity) {}

  private record Line(String name, double unitPrice, int quantity, double lineTotal) {}

  private static final class Group {
    final String shop;
    final List<Line> lines = new ArrayList<>();
    double subtotal;

    Group(String shop) {
      this.shop = shop;
    }
  }

  private static double cartSubtotal(JsonNode cart) {
    double s = 0;
    for (JsonNode i : cart) s += i.path("price").asDouble() * i.path("quantity").asInt();
    return s;
  }

  private Object estimateCheckout(ObjectNode args, ToolContext ctx) {
    boolean useMyCart = args.path("useMyCart").isBoolean() && args.get("useMyCart").asBoolean();
    List<Wanted> wanted = new ArrayList<>();
    if (useMyCart) {
      if (ctx.userId() == null) return error("NOT_LOGGED_IN");
      for (JsonNode c : api.cart(ctx.userId())) {
        wanted.add(new Wanted(c.path("productId").asString(""), c.path("quantity").asInt()));
      }
      if (wanted.isEmpty()) return error("CART_EMPTY");
    } else if (args.path("items").isArray()) {
      for (JsonNode i : args.get("items")) {
        String key = i.isObject() ? str(i.get("idOrSlug")) : null;
        Double q = i.isObject() ? num(i.get("quantity")) : null;
        int quantity = (int) Math.max(1, Math.floor(q != null ? q : 1));
        if (key != null) wanted.add(new Wanted(key, quantity));
        if (wanted.size() >= 20) break;
      }
    }
    if (wanted.isEmpty()) return error("NO_ITEMS");

    JsonNode found = api.resolveProducts(wanted.stream().map(Wanted::key).distinct().toList());
    List<String> problems = new ArrayList<>();
    Map<String, Group> groups = new LinkedHashMap<>();
    double grandSubtotal = 0;
    for (Wanted w : wanted) {
      JsonNode p = null;
      for (JsonNode f : found) {
        if (w.key().equals(f.path("id").asString()) || w.key().equals(f.path("slug").asString())) {
          p = f;
          break;
        }
      }
      if (p == null || !p.path("visible").asBoolean()) {
        problems.add("Không tìm thấy hoặc đã ngừng bán: " + w.key());
        continue;
      }
      ctx.collect(card(p.get("card")));
      int stock = p.path("stock").asInt();
      String pname = p.path("name").asString();
      if (stock < w.quantity()) {
        problems.add("\"" + pname + "\" chỉ còn " + stock + " sản phẩm (bạn muốn " + w.quantity() + ")");
      }
      double unitPrice = p.path("sellingPrice").asDouble();
      double lineTotal = unitPrice * w.quantity();
      grandSubtotal += lineTotal;
      String shopId = p.hasNonNull("shopId") ? p.get("shopId").asString() : "__platform__";
      String shopName = p.hasNonNull("shopName") ? p.get("shopName").asString() : PLATFORM_SHOP_NAME;
      Group g = groups.computeIfAbsent(shopId, k -> new Group(shopName));
      g.lines.add(new Line(pname, unitPrice, w.quantity(), lineTotal));
      g.subtotal += lineTotal;
    }
    if (groups.isEmpty()) return error("NO_VALID_ITEMS", "problems", problems);

    List<Group> groupList = new ArrayList<>(groups.values());
    double shippingTotal = 0;
    for (Group g : groupList) shippingTotal += g.subtotal >= FREE_SHIP_THRESHOLD ? 0 : SHIPPING_FEE;

    // Thử từng mã bằng đúng logic validate của hệ thống (kể cả "đã dùng rồi")
    List<String> requested = new ArrayList<>();
    if (args.path("couponCodes").isArray()) {
      for (JsonNode c : args.get("couponCodes")) {
        String s = str(c);
        if (s != null) requested.add(s);
      }
    }
    List<String> codes = requested.size() > 10 ? requested.subList(0, 10) : requested;
    JsonNode evaluated = api.evaluateCoupons(codes, grandSubtotal, ctx.userId());

    record CouponResult(String code, boolean valid, double discount, String reason) {}
    List<CouponResult> couponResults = new ArrayList<>();
    double firstSubtotal = groupList.get(0).subtotal;
    for (JsonNode r : evaluated) {
      boolean valid = r.path("valid").asBoolean();
      // Hệ thống trừ toàn bộ tiền giảm vào đơn đầu tiên (tối đa = tạm tính đơn đó)
      double discount = valid ? Math.min(r.path("discountAmount").asDouble(), firstSubtotal) : 0;
      couponResults.add(
          new CouponResult(r.path("code").asString(), valid, discount, valid ? null : r.path("reason").asString(null)));
    }
    couponResults.sort((a, b) -> Double.compare(b.discount(), a.discount()));
    CouponResult best =
        couponResults.stream().filter(c -> c.valid() && c.discount() > 0).findFirst().orElse(null);

    // Tính theo giỏ thật và có mã lợi nhất -> sẵn nút "Áp mã" (chỉ mở /cart, không đổi dữ liệu).
    // Không phụ thuộc việc model có nhớ gọi propose_action hay không.
    if (useMyCart && best != null) {
      synchronized (ctx) {
        if (ctx.actionCount() < ToolContext.MAX_ACTIONS && !ctx.hasAction("apply_coupon")) {
          ctx.addAction(applyCoupon(best.code(), best.discount()));
        }
      }
    }

    double totalWithoutCoupon = grandSubtotal + shippingTotal;
    Map<String, Object> out = new LinkedHashMap<>();
    List<Map<String, Object>> orders = new ArrayList<>();
    for (Group g : groupList) {
      Map<String, Object> o = new LinkedHashMap<>();
      o.put("shop", g.shop);
      List<Map<String, Object>> lines = new ArrayList<>();
      for (Line l : g.lines) {
        Map<String, Object> lm = new LinkedHashMap<>();
        lm.put("name", l.name());
        lm.put("unitPrice", ChatText.num(l.unitPrice()));
        lm.put("quantity", l.quantity());
        lm.put("lineTotal", ChatText.num(l.lineTotal()));
        lines.add(lm);
      }
      o.put("lines", lines);
      o.put("subtotal", ChatText.num(g.subtotal));
      o.put("shippingFee", ChatText.num(g.subtotal >= FREE_SHIP_THRESHOLD ? 0 : SHIPPING_FEE));
      orders.add(o);
    }
    out.put("orders", orders);
    if (groupList.size() > 1) {
      out.put(
          "splitNote",
          "Giỏ hàng sẽ được tách thành " + groupList.size() + " đơn theo shop, mỗi đơn tính phí ship riêng.");
    }
    out.put("grandSubtotal", ChatText.num(grandSubtotal));
    out.put("shippingTotal", ChatText.num(shippingTotal));
    out.put("totalWithoutCoupon", ChatText.num(totalWithoutCoupon));
    List<Map<String, Object>> coupons = new ArrayList<>();
    for (CouponResult c : couponResults) {
      Map<String, Object> cm = new LinkedHashMap<>();
      cm.put("code", c.code());
      cm.put("valid", c.valid());
      cm.put("discount", ChatText.num(c.discount()));
      if (c.reason() != null) cm.put("reason", c.reason());
      coupons.add(cm);
    }
    out.put("coupons", coupons);
    if (best != null) {
      out.put("couponNote", "Mã CHƯA được áp: khách tự nhập ở /cart hoặc bấm nút \"Áp mã\" (nếu có).");
      Map<String, Object> b = new LinkedHashMap<>();
      b.put("code", best.code());
      b.put("discount", ChatText.num(best.discount()));
      b.put("totalToPay", ChatText.num(totalWithoutCoupon - best.discount()));
      out.put("bestCoupon", b);
    } else {
      out.put("bestCoupon", null);
    }
    out.put(
        "couponCheckedForUser",
        ctx.userId() != null ? (Object) true : "Chưa đăng nhập — chưa kiểm tra được mã đã dùng hay chưa");
    out.put("problems", problems);
    return out;
  }

  // --------------------------------------------------------------- my account

  private Object getMyCart(String userId) {
    JsonNode cart = api.cart(userId);
    List<Map<String, Object>> items = new ArrayList<>();
    for (JsonNode i : cart) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("name", i.path("name").asString(null));
      m.put("slug", i.path("slug").asString(null));
      m.put("unitPrice", ChatText.num(i.path("price").asDouble()));
      m.put("quantity", i.path("quantity").asInt());
      m.put("stock", i.path("stock").asInt());
      items.add(m);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("items", items);
    out.put("itemCount", items.size());
    out.put("subtotal", ChatText.num(cartSubtotal(cart)));
    out.put(
        "note",
        items.isEmpty()
            ? "Giỏ hàng trống."
            : "Dùng estimate_checkout với useMyCart=true để tính phí ship và mã giảm giá.");
    return out;
  }

  // ------------------------------------------------------------------ actions

  private static Map<String, Object> applyCoupon(String code, double discount) {
    Map<String, Object> a = new LinkedHashMap<>();
    a.put("type", "apply_coupon");
    a.put("label", "Áp mã " + code + " ở giỏ hàng (-" + ChatText.formatVnd(discount) + "đ)");
    a.put("code", code);
    return a;
  }

  private static Map<String, Object> pushed(ToolContext ctx, Map<String, Object> action) {
    ctx.addAction(action);
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("ok", true);
    m.put(
        "note",
        "Đã hiện nút xác nhận cho khách. Nói khách bấm nút để thực hiện; KHÔNG nói là đã làm xong.");
    return m;
  }

  /** Sản phẩm đang bán theo id (UUID) hoặc slug, null nếu không có. */
  private JsonNode findVisibleProduct(String key) {
    boolean isId = UUID_RE.matcher(key).matches();
    for (JsonNode p : api.resolveProducts(List.of(key))) {
      String match = isId ? p.path("id").asString() : p.path("slug").asString();
      if ((isId ? key.equalsIgnoreCase(match) : key.equals(match)) && p.path("visible").asBoolean()) return p;
    }
    return null;
  }

  /**
   * Kiểm tra trước điều kiện của thao tác rồi đưa vào danh sách nút xác nhận. Không ghi gì: khi khách
   * bấm, frontend gọi API thật (vẫn được kiểm tra lại).
   */
  private Object proposeAction(ObjectNode args, ToolContext ctx) {
    if (ctx.actionCount() >= ToolContext.MAX_ACTIONS) {
      return error("TOO_MANY_ACTIONS", "max", ToolContext.MAX_ACTIONS);
    }
    String action = str(args.get("action"));
    String userId = ctx.userId();
    if (!"add_to_cart".equals(action) && userId == null) return error("NOT_LOGGED_IN");

    switch (action == null ? "" : action) {
      case "add_to_cart" -> {
        String key = str(args.get("idOrSlug"));
        if (key == null) return error("idOrSlug is required");
        JsonNode p = findVisibleProduct(key);
        if (p == null) return error("PRODUCT_NOT_FOUND");
        int stock = p.path("stock").asInt();
        if (stock <= 0) return error("OUT_OF_STOCK");
        if (userId != null && userId.equals(p.path("shopOwnerId").asString(null))) {
          return error("OWN_PRODUCT", "message", "Không thể mua sản phẩm của shop mình");
        }
        Double q = num(args.get("quantity"));
        int quantity = (int) Math.min(Math.max(Math.floor(q != null ? q : 1), 1), stock);
        ProductCard card = card(p.get("card"));
        ctx.collect(card);
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("type", "add_to_cart");
        a.put("label", "Thêm " + quantity + " × " + card.name() + " vào giỏ");
        a.put("product", card);
        a.put("quantity", quantity);
        return pushed(ctx, a);
      }
      case "apply_coupon" -> {
        String code = str(args.get("couponCode"));
        if (code == null) return error("couponCode is required");
        code = code.toUpperCase(Locale.ROOT);
        JsonNode cart = api.cart(userId);
        if (cart.isEmpty()) return error("CART_EMPTY");
        JsonNode r = api.evaluateCoupons(List.of(code), cartSubtotal(cart), userId).path(0);
        if (!r.path("valid").asBoolean()) {
          return error("COUPON_INVALID", "message", r.path("reason").asString(null));
        }
        return pushed(ctx, applyCoupon(r.path("code").asString(), r.path("discountAmount").asDouble()));
      }
      case "cancel_order" -> {
        String code = str(args.get("orderCode"));
        if (code == null) return error("orderCode is required");
        JsonNode o = api.orderByCode(userId, code.toUpperCase(Locale.ROOT));
        if (o == null) return error("ORDER_NOT_FOUND");
        String status = o.path("status").asString();
        if (!"pending".equals(status)) {
          Map<String, Object> e = error("NOT_CANCELLABLE", "status", status);
          e.put("message", "Chỉ hủy được đơn đang chờ xác nhận; trường hợp khác hãy đề xuất create_complaint.");
          return e;
        }
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("type", "cancel_order");
        a.put("label", "Hủy đơn " + o.path("orderCode").asString());
        a.put("orderId", o.path("id").asString());
        a.put("orderCode", o.path("orderCode").asString());
        return pushed(ctx, a);
      }
      case "create_complaint" -> {
        String subject = str(args.get("subject"));
        String content = str(args.get("content"));
        if (subject != null) subject = slice(subject, 200);
        if (content != null) content = slice(content, 5000);
        if (subject == null || subject.length() < 3) return error("subject is required (>=3 chars)");
        if (content == null || content.length() < 5) return error("content is required (>=5 chars)");
        JsonNode order = null;
        String code = str(args.get("orderCode"));
        if (code != null) {
          order = api.orderByCode(userId, code.toUpperCase(Locale.ROOT));
          if (order == null) return error("ORDER_NOT_FOUND");
        }
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("type", "create_complaint");
        a.put(
            "label",
            order != null
                ? "Gửi khiếu nại cho đơn " + order.path("orderCode").asString()
                : "Gửi yêu cầu hỗ trợ tới nhân viên");
        a.put("orderId", order != null ? order.path("id").asString() : null);
        a.put("orderCode", order != null ? order.path("orderCode").asString() : null);
        a.put("subject", subject);
        a.put("content", content);
        return pushed(ctx, a);
      }
      case "contact_seller" -> {
        String content = str(args.get("content"));
        String message = content == null ? "" : slice(content, 2000);
        String key = str(args.get("idOrSlug"));
        if (key != null) {
          JsonNode p = findVisibleProduct(key);
          if (p == null) return error("PRODUCT_NOT_FOUND");
          if (userId.equals(p.path("shopOwnerId").asString(null))) return error("OWN_PRODUCT");
          ProductCard card = card(p.get("card"));
          ctx.collect(card);
          String shopName = p.hasNonNull("shopName") ? p.get("shopName").asString() : PLATFORM_SHOP_NAME;
          Map<String, Object> a = new LinkedHashMap<>();
          a.put("type", "contact_seller");
          a.put("label", "Chat với " + shopName + " về " + card.name());
          a.put("productId", card.id());
          a.put("shopId", p.hasNonNull("shopId") ? p.get("shopId").asString() : null);
          a.put("message", message);
          return pushed(ctx, a);
        }
        String shopName = str(args.get("shopName"));
        if (shopName != null) {
          JsonNode shop = api.shopToContact(shopName);
          if (shop == null) return error("SHOP_NOT_FOUND");
          if (userId.equals(shop.path("ownerId").asString(null))) return error("OWN_SHOP");
          Map<String, Object> a = new LinkedHashMap<>();
          a.put("type", "contact_seller");
          a.put("label", "Chat với shop " + shop.path("name").asString());
          a.put("productId", null);
          a.put("shopId", shop.path("id").asString());
          a.put("message", message);
          return pushed(ctx, a);
        }
        // Không nêu sản phẩm/shop -> chuyển cho nhân viên CSKH của sàn
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("type", "contact_seller");
        a.put("label", "Chat với nhân viên CSKH");
        a.put("productId", null);
        a.put("shopId", null);
        a.put("message", message);
        return pushed(ctx, a);
      }
      default -> {
        return error("Unknown action " + (action == null ? "undefined" : action));
      }
    }
  }
}
