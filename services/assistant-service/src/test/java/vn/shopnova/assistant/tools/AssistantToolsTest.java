package vn.shopnova.assistant.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.assistant.chat.ProductCard;
import vn.shopnova.assistant.chat.ToolContext;

class AssistantToolsTest {

  static final ObjectMapper M = JsonMapper.builder().build();

  final Backends api = mock(Backends.class);
  final AssistantTools tools = new AssistantTools(api, M);

  static JsonNode json(String s) {
    return M.readTree(s.replace('\'', '"'));
  }

  static ObjectNode args(String s) {
    return (ObjectNode) json(s);
  }

  static String product(String id, String slug, String name, int price, int stock, String shopId, String shopName,
      String owner) {
    return ("{'id':'%s','slug':'%s','name':'%s','sellingPrice':%d,'stock':%d,'visible':true,'shopId':%s,"
            + "'shopName':%s,'shopOwnerId':%s,'card':{'id':'%s','slug':'%s','name':'%s','price':%d,'salePrice':null,"
            + "'thumbnailUrl':null,'ratingAvg':0,'stock':%d}}")
        .formatted(id, slug, name, price, stock, q(shopId), q(shopName), q(owner), id, slug, name, price, stock);
  }

  static String q(String s) {
    return s == null ? "null" : "'" + s + "'";
  }

  @Test
  void personalToolsNeedLogin() {
    assertThat(tools.execute("get_my_orders", args("{}"), new ToolContext(null)))
        .isEqualTo(Map.of("error", "NOT_LOGGED_IN"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void estimateCheckoutSplitsByShopAndPicksBestCouponForTheCart() {
    when(api.cart("u1")).thenReturn(json("[{'productId':'a','quantity':2},{'productId':'b','quantity':1}]"));
    when(api.resolveProducts(anyList()))
        .thenReturn(
            json(
                "["
                    + product("a", "pa", "Chuột", 100000, 1, "s1", "Shop A", "o1")
                    + ","
                    + product("b", "pb", "Laptop", 600000, 5, null, null, null)
                    + "]"));
    when(api.evaluateCoupons(eq(List.of()), anyDouble(), eq("u1")))
        .thenReturn(
            json(
                "[{'code':'BIG','valid':true,'discountAmount':300000},"
                    + "{'code':'OLD','valid':false,'discountAmount':0,'reason':'Mã giảm giá đã hết hạn'}]"));
    ToolContext ctx = new ToolContext("u1");

    @SuppressWarnings("unchecked")
    Map<String, Object> res = (Map<String, Object>) tools.execute("estimate_checkout", args("{'useMyCart':true}"), ctx);

    verify(api).evaluateCoupons(List.of(), 800000.0, "u1");
    assertThat(res.get("grandSubtotal")).isEqualTo(800000L);
    // đơn shop A 200k < 500k -> 30k ship; đơn Sàn 600k -> freeship
    assertThat(res.get("shippingTotal")).isEqualTo(30000L);
    assertThat(res.get("splitNote")).asString().contains("2 đơn");
    // giảm tối đa bằng tạm tính đơn đầu tiên (200k)
    assertThat(res.get("bestCoupon")).isEqualTo(Map.of("code", "BIG", "discount", 200000L, "totalToPay", 630000L));
    assertThat((List<Object>) res.get("problems")).containsExactly("\"Chuột\" chỉ còn 1 sản phẩm (bạn muốn 2)");
    assertThat(ctx.actions()).hasSize(1);
    assertThat(ctx.actions().get(0))
        .containsEntry("type", "apply_coupon")
        .containsEntry("label", "Áp mã BIG ở giỏ hàng (-200.000đ)");
    assertThat(ctx.collected()).extracting(ProductCard::id).containsExactly("a", "b");
  }

  @Test
  void addToCartRejectsOwnProductAndClampsQuantity() {
    when(api.resolveProducts(List.of("pa")))
        .thenReturn(json("[" + product("a", "pa", "Chuột", 100000, 3, "s1", "Shop A", "owner") + "]"));
    assertThat(
            tools.execute(
                "propose_action", args("{'action':'add_to_cart','idOrSlug':'pa'}"), new ToolContext("owner")))
        .isEqualTo(Map.of("error", "OWN_PRODUCT", "message", "Không thể mua sản phẩm của shop mình"));

    ToolContext guest = new ToolContext(null);
    tools.execute("propose_action", args("{'action':'add_to_cart','idOrSlug':'pa','quantity':9}"), guest);
    tools.execute("propose_action", args("{'action':'add_to_cart','idOrSlug':'pa','quantity':9}"), guest);
    assertThat(guest.actions()).hasSize(1);
    assertThat(guest.actions().get(0)).containsEntry("quantity", 3).containsEntry("label", "Thêm 3 × Chuột vào giỏ");
  }

  @Test
  void cancelOrderOnlyForPendingOrders() {
    when(api.orderByCode("u1", "ORD-1"))
        .thenReturn(json("{'id':'o1','orderCode':'ORD-1','status':'shipping'}"));
    @SuppressWarnings("unchecked")
    Map<String, Object> res =
        (Map<String, Object>)
            tools.execute("propose_action", args("{'action':'cancel_order','orderCode':'ord-1'}"), new ToolContext("u1"));
    assertThat(res).containsEntry("error", "NOT_CANCELLABLE").containsEntry("status", "shipping");

    ToolContext guest = new ToolContext(null);
    assertThat(tools.execute("propose_action", args("{'action':'cancel_order','orderCode':'ORD-1'}"), guest))
        .isEqualTo(Map.of("error", "NOT_LOGGED_IN"));
    verify(api, never()).orderByCode(any(), eq("ORD-2"));
  }

  @Test
  void contactSellerWithoutProductGoesToCustomerCare() {
    ToolContext ctx = new ToolContext("u1");
    tools.execute("propose_action", args("{'action':'contact_seller','content':'Tôi cần hỗ trợ'}"), ctx);
    assertThat(ctx.actions().get(0))
        .containsEntry("label", "Chat với nhân viên CSKH")
        .containsEntry("message", "Tôi cần hỗ trợ")
        .containsEntry("shopId", null);
  }
}
