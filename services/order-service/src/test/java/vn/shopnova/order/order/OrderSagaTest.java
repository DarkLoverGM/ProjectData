package vn.shopnova.order.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.common.messaging.RealtimePublisher;
import vn.shopnova.order.client.CouponClient;
import vn.shopnova.order.client.CustomerClient;
import vn.shopnova.order.client.ProductClient;
import vn.shopnova.order.client.ProductSnapshot;
import vn.shopnova.order.client.ShopClient;
import vn.shopnova.order.messaging.dto.OrderEventMessage;
import vn.shopnova.order.order.OrderDtos.CreateOrderDto;
import vn.shopnova.order.order.OrderDtos.OrderItemDto;

/** Saga đặt hàng (CONTRACTS §6): thứ tự bước và bù trừ coupon/stock — mọi phụ thuộc là mock. */
class OrderSagaTest {

  final ObjectMapper mapper = JsonMapper.builder().build();
  OrderRepository orders;
  OrderDetailRepository details;
  OrderAssembler assembler;
  CustomerClient customers;
  ProductClient products;
  CouponClient coupons;
  OutboxEventPublisher outbox;
  OrderService service;

  final UUID userId = UUID.randomUUID();
  final UUID customerId = UUID.randomUUID();
  final UUID couponId = UUID.randomUUID();
  ProductSnapshot product;

  @BeforeEach
  void setUp() {
    orders = mock(OrderRepository.class);
    details = mock(OrderDetailRepository.class);
    assembler = mock(OrderAssembler.class);
    customers = mock(CustomerClient.class);
    products = mock(ProductClient.class);
    coupons = mock(CouponClient.class);
    outbox = mock(OutboxEventPublisher.class);
    PlatformTransactionManager txm = mock(PlatformTransactionManager.class);
    when(txm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    service = new OrderService(orders, details, assembler, customers, products, mock(ShopClient.class), coupons,
        outbox, mock(RealtimePublisher.class), mapper, txm);

    ObjectNode customer = mapper.createObjectNode();
    customer.put("id", customerId.toString());
    when(customers.getOrCreateCustomer(userId)).thenReturn(customer);
    product = new ProductSnapshot(UUID.randomUUID(), "P", "p", "SKU", BigDecimal.valueOf(200_000), null, 10, 0,
        null, List.of(), true, "approved", null, null, null, null, null, null, null);
    when(products.lookupProducts(any())).thenReturn(List.of(product));
    when(orders.save(any(OrderEntity.class))).thenAnswer(inv -> {
      OrderEntity o = inv.getArgument(0);
      org.springframework.test.util.ReflectionTestUtils.setField(o, "id", UUID.randomUUID());
      return o;
    });
    OrderView view = new OrderView();
    view.id = UUID.randomUUID();
    when(assembler.many(anyList(), any(), anyMap())).thenReturn(List.of(view));
  }

  CreateOrderDto dto(String coupon) {
    return new CreateOrderDto(List.of(new OrderItemDto(product.id().toString(), 2)), "Nguyen Van A",
        "0901234567", "123 Le Loi, Q1", "cod", coupon, null, null);
  }

  @Test
  void redeemsCouponBeforeReservingStockAndPublishesV2Payload() {
    when(coupons.redeem(any(), eq("SALE10"), any(), eq(userId)))
        .thenReturn(new CouponClient.Redeemed(couponId, "SALE10", BigDecimal.valueOf(40_000)));

    service.create(userId.toString(), dto("SALE10"), null);

    ArgumentCaptor<UUID> redeemRes = ArgumentCaptor.forClass(UUID.class);
    verify(coupons).redeem(redeemRes.capture(), eq("SALE10"),
        org.mockito.ArgumentMatchers.argThat(a -> a.compareTo(BigDecimal.valueOf(400_000)) == 0), eq(userId));
    verify(products).reserveStock(eq(redeemRes.getValue()), anyList());
    verify(coupons, never()).release(any());

    @SuppressWarnings("unchecked")
    ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
    verify(outbox).publish(eq("order.placed"), payload.capture());
    Map<String, Object> p = payload.getValue();
    assertThat(p.get("reservationId")).isEqualTo(redeemRes.getValue());
    assertThat(p.get("couponId")).isEqualTo(couponId);
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> refs = (List<Map<String, Object>>) p.get("orders");
    assertThat(refs).hasSize(1);
    assertThat(refs.get(0)).containsKeys("id", "orderCode", "createdAt").containsEntry("couponId", couponId);

    ArgumentCaptor<OrderEntity> saved = ArgumentCaptor.forClass(OrderEntity.class);
    verify(orders).save(saved.capture());
    assertThat(saved.getValue().getReservationId()).isEqualTo(redeemRes.getValue());
    assertThat(saved.getValue().getDiscountAmount()).isEqualByComparingTo("40000");
  }

  @Test
  void couponValidationErrorStopsSagaWithoutCompensation() {
    when(coupons.redeem(any(), any(), any(), any())).thenThrow(ApiException.badRequest("Mã giảm giá đã hết hạn"));

    assertThatThrownBy(() -> service.create(userId.toString(), dto("OLD"), null))
        .isInstanceOf(ApiException.class).hasMessage("Mã giảm giá đã hết hạn");
    verify(products, never()).reserveStock(any(), anyList());
    verify(coupons, never()).release(any());
  }

  @Test
  void couponServiceDownReleasesPossiblyHeldCoupon() {
    when(coupons.redeem(any(), any(), any(), any())).thenThrow(ApiException.serviceUnavailable("down"));

    assertThatThrownBy(() -> service.create(userId.toString(), dto("SALE10"), null)).isInstanceOf(ApiException.class);
    verify(coupons).release(any());
    verify(products, never()).reserveStock(any(), anyList());
  }

  @Test
  void outOfStockReleasesCouponButNotStock() {
    when(coupons.redeem(any(), any(), any(), any()))
        .thenReturn(new CouponClient.Redeemed(couponId, "SALE10", BigDecimal.TEN));
    doThrow(ApiException.badRequest("Sản phẩm \"P\" không đủ hàng")).when(products).reserveStock(any(), anyList());

    assertThatThrownBy(() -> service.create(userId.toString(), dto("SALE10"), null)).isInstanceOf(ApiException.class);
    verify(coupons).release(any());
    verify(products, never()).releaseStock(any());
    verify(outbox, never()).publish(any(), any());
  }

  @Test
  void localTransactionFailureReleasesStockAndCoupon() {
    when(coupons.redeem(any(), any(), any(), any()))
        .thenReturn(new CouponClient.Redeemed(couponId, "SALE10", BigDecimal.TEN));
    when(orders.save(any(OrderEntity.class))).thenThrow(new IllegalStateException("db down"));

    assertThatThrownBy(() -> service.create(userId.toString(), dto("SALE10"), null))
        .isInstanceOf(IllegalStateException.class);
    ArgumentCaptor<UUID> res = ArgumentCaptor.forClass(UUID.class);
    verify(products).releaseStock(res.capture());
    verify(coupons).release(res.getValue());
  }

  @Test
  void noCouponMeansNoCouponCalls() {
    service.create(userId.toString(), dto(null), null);
    verify(coupons, never()).redeem(any(), any(), any(), any());
    verify(coupons, never()).release(any());
  }

  @Test
  void cancelPublishesCouponAndReservation() {
    UUID orderId = UUID.randomUUID();
    UUID reservationId = UUID.randomUUID();
    OrderEntity o = new OrderEntity();
    org.springframework.test.util.ReflectionTestUtils.setField(o, "id", orderId);
    o.setUserId(userId);
    o.setCouponId(couponId);
    o.setReservationId(reservationId);
    o.setStatus(OrderEnums.OrderStatus.pending);
    when(orders.findById(orderId)).thenReturn(java.util.Optional.of(o));
    when(orders.transition(eq(orderId), any(), any(), any(Instant.class))).thenReturn(1);
    when(details.findByOrderIdOrderByCreatedAtAsc(orderId)).thenReturn(List.of());
    when(assembler.one(any(), any())).thenReturn(new OrderView());

    service.cancel(orderId, userId.toString(), "customer");

    @SuppressWarnings("unchecked")
    ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
    verify(outbox).publish(eq("order.cancelled"), payload.capture());
    assertThat(payload.getValue()).containsEntry("orderId", orderId).containsEntry("couponId", couponId)
        .containsEntry("reservationId", reservationId).containsKey("items");
  }

  @Test
  void updateStatusPublishesStatusChangedForNotificationService() {
    UUID orderId = UUID.randomUUID();
    OrderEntity o = new OrderEntity();
    org.springframework.test.util.ReflectionTestUtils.setField(o, "id", orderId);
    o.setUserId(userId);
    o.setStatus(OrderEnums.OrderStatus.pending);
    o.setPaymentStatus(OrderEnums.PaymentStatus.unpaid);
    when(orders.findById(orderId)).thenReturn(java.util.Optional.of(o));
    OrderView view = new OrderView();
    view.id = orderId;
    view.orderCode = "ORD-1";
    view.userId = userId;
    view.status = OrderEnums.OrderStatus.confirmed;
    view.paymentStatus = OrderEnums.PaymentStatus.unpaid;
    view.totalAmount = BigDecimal.TEN;
    when(assembler.one(any(), any())).thenReturn(view);

    service.updateStatus(orderId, new OrderDtos.UpdateOrderStatusDto("confirmed", null));

    ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
    verify(outbox).publish(eq("order.status-changed"), payload.capture());
    OrderEventMessage event = (OrderEventMessage) payload.getValue();
    assertThat(event.eventId()).isNotNull();
    assertThat(event.eventType()).isEqualTo("order.status-changed");
    assertThat(event.orderId()).isEqualTo(orderId);
    assertThat(event.userId()).isEqualTo(userId);
    assertThat(event.status()).isEqualTo("confirmed");
    assertThat(event.paymentStatus()).isEqualTo("unpaid");
  }

  @Test
  void statusChangedOutboxFailureDoesNotBreakUpdate() {
    UUID orderId = UUID.randomUUID();
    OrderEntity o = new OrderEntity();
    org.springframework.test.util.ReflectionTestUtils.setField(o, "id", orderId);
    when(orders.findById(orderId)).thenReturn(java.util.Optional.of(o));
    OrderView view = new OrderView();
    view.id = orderId;
    when(assembler.one(any(), any())).thenReturn(view);
    doThrow(new RuntimeException("db down")).when(outbox).publish(eq("order.status-changed"), any());

    assertThat(service.updateStatus(orderId, new OrderDtos.UpdateOrderStatusDto("shipping", null))).isSameAs(view);
  }
}
