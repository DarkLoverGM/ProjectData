package vn.shopnova.assistant.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import vn.shopnova.assistant.catalog.CatalogComposer;
import vn.shopnova.assistant.catalog.RefData;
import vn.shopnova.assistant.catalog.Refs;
import vn.shopnova.common.internal.InternalClient;

class BackendsTest {

  static final ObjectMapper M = JsonMapper.builder().build();

  @Test
  void orderSummariesGetTheShopNameInPlaceOfShopId() {
    UUID shop = UUID.randomUUID();
    RefData refData = mock(RefData.class);
    when(refData.orEmpty())
        .thenReturn(new Refs(List.of(), List.of(), List.of(new Refs.Shop(shop, "Shop A", "approved", 5, null))));
    Backends backends =
        new Backends(mock(InternalClient.class), mock(CatalogComposer.class), refData, M);

    ArrayNode orders =
        (ArrayNode)
            M.readTree(
                ("[{'orderCode':'A','totalAmount':1,'shopId':'%s','shipperAssigned':false},"
                        + "{'orderCode':'B','shopId':null},{'orderCode':'C','shopId':'%s'}]")
                    .formatted(shop, UUID.randomUUID())
                    .replace('\'', '"'));
    ArrayNode out = backends.withShopNames(orders);

    JsonNode first = out.get(0);
    assertThat(first.get("shop").asString()).isEqualTo("Shop A");
    assertThat(first.has("shopId")).isFalse();
    // giữ vị trí khóa như tóm tắt đơn của v1: ... totalAmount, shop, shipperAssigned ...
    assertThat(List.copyOf(first.propertyNames())).containsExactly("orderCode", "totalAmount", "shop", "shipperAssigned");
    assertThat(out.get(1).get("shop").asString()).isEqualTo("ShopNova Mall");
    // shop không còn / shop-service lỗi -> null
    assertThat(out.get(2).get("shop").isNull()).isTrue();
  }
}
