package vn.shopnova.order.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.order.order.OrderEntity;
import vn.shopnova.order.order.OrderEnums;

class AssistantOrderServiceTest {

  @Test
  @SuppressWarnings("unchecked")
  void summaryKeepsShopIdForTheAssistantAndSuggestsNextSteps() {
    UUID shop = UUID.randomUUID();
    OrderEntity o = new OrderEntity();
    o.setOrderCode("ORD-1");
    o.setStatus(OrderEnums.OrderStatus.pending);
    o.setPaymentMethod(OrderEnums.PaymentMethod.bank_transfer);
    o.setTotalAmount(new BigDecimal("330000.00"));
    o.setShopId(shop);

    Map<String, Object> m = AssistantOrderService.summary(o, List.of(), false);

    assertThat(m).doesNotContainKey("id").containsEntry("shopId", shop).containsEntry("totalAmount", 330000L);
    assertThat(List.copyOf(m.keySet()))
        .containsSubsequence("totalAmount", "shopId", "shipperAssigned", "deliveredAt", "items", "nextSteps");
    assertThat((List<String>) m.get("nextSteps"))
        .hasSize(2)
        .anyMatch(s -> s.contains("chuyển khoản đủ 330000đ") && s.contains("ORD-1"));
  }
}
