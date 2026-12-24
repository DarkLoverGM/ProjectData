package vn.shopnova.coupon.redemption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.coupon.coupon.Coupon;
import vn.shopnova.coupon.coupon.CouponRepository;
import vn.shopnova.coupon.coupon.CouponService;
import vn.shopnova.coupon.coupon.CouponViews.ValidateResult;
import vn.shopnova.coupon.redemption.CouponRedemption.Status;
import vn.shopnova.coupon.redemption.RedemptionService.OrderRef;

class RedemptionServiceTest {

  CouponRedemptionRepository redemptions;
  CouponRepository coupons;
  CouponService couponService;
  RedemptionService service;

  final UUID reservationId = UUID.randomUUID();
  final UUID userId = UUID.randomUUID();
  final UUID couponId = UUID.randomUUID();
  Coupon coupon;

  @BeforeEach
  void setUp() {
    redemptions = mock(CouponRedemptionRepository.class);
    coupons = mock(CouponRepository.class);
    couponService = mock(CouponService.class);
    service = new RedemptionService(redemptions, coupons, couponService);
    coupon = new Coupon();
    coupon.setId(couponId);
    coupon.setCode("SALE10");
    when(redemptions.findForUpdate(reservationId)).thenReturn(Optional.empty());
    when(coupons.existsById(couponId)).thenReturn(true);
  }

  CouponRedemption row(Status status, UUID orderId) {
    CouponRedemption r = new CouponRedemption(reservationId, couponId, userId, status, BigDecimal.valueOf(5000));
    r.setOrderId(orderId);
    ReflectionTestUtils.setField(r, "createdAt", Instant.now());
    when(redemptions.findForUpdate(reservationId)).thenReturn(Optional.of(r));
    return r;
  }

  @Test
  void redeemValidatesIncrementsAndRecordsReserved() {
    when(couponService.check("sale10", BigDecimal.valueOf(100_000), userId.toString()))
        .thenReturn(new ValidateResult(coupon, BigDecimal.valueOf(10_000)));
    when(coupons.incrementUsedIfAvailable(couponId)).thenReturn(1);

    var res = service.redeem(reservationId, "sale10", BigDecimal.valueOf(100_000), userId);

    assertThat(res.couponId()).isEqualTo(couponId);
    assertThat(res.code()).isEqualTo("SALE10");
    assertThat(res.discountAmount()).isEqualByComparingTo("10000");
    verify(redemptions).saveAndFlush(org.mockito.ArgumentMatchers.argThat(r ->
        r.getStatus() == Status.reserved && r.getReservationId().equals(reservationId)
            && r.getUserId().equals(userId)));
  }

  @Test
  void redeemFailsWhenLastUseTakenConcurrently() {
    when(couponService.check(anyString(), any(), any())).thenReturn(new ValidateResult(coupon, BigDecimal.ONE));
    when(coupons.incrementUsedIfAvailable(couponId)).thenReturn(0);

    assertThatThrownBy(() -> service.redeem(reservationId, "SALE10", BigDecimal.TEN, userId))
        .isInstanceOf(ApiException.class).hasMessage("Mã giảm giá đã hết lượt sử dụng");
    verify(redemptions, never()).saveAndFlush(any());
  }

  @Test
  void redeemIsIdempotentPerReservation() {
    row(Status.reserved, null);
    when(coupons.findById(couponId)).thenReturn(Optional.of(coupon));

    var res = service.redeem(reservationId, "SALE10", BigDecimal.TEN, userId);

    assertThat(res.discountAmount()).isEqualByComparingTo("5000");
    verify(couponService, never()).check(any(), any(), any());
    verify(coupons, never()).incrementUsedIfAvailable(any());
  }

  @Test
  void redeemAfterReleaseIsRejected() {
    row(Status.released, null);
    assertThatThrownBy(() -> service.redeem(reservationId, "SALE10", BigDecimal.TEN, userId))
        .isInstanceOf(ApiException.class).hasMessage(RedemptionService.ALREADY_RELEASED);
  }

  @Test
  void releaseReservedDecrementsOnce() {
    CouponRedemption r = row(Status.reserved, null);
    assertThat(service.release(reservationId)).containsEntry("status", "released");
    assertThat(r.getStatus()).isEqualTo(Status.released);
    verify(coupons).decrementUsed(couponId);

    // gọi lại: đã released → không trừ nữa
    org.mockito.Mockito.clearInvocations(coupons);
    service.release(reservationId);
    verify(coupons, never()).decrementUsed(any());
  }

  @Test
  void releaseKeepsConfirmedRedemption() {
    row(Status.confirmed, UUID.randomUUID());
    assertThat(service.release(reservationId)).containsEntry("status", "confirmed");
    verify(coupons, never()).decrementUsed(any());
  }

  @Test
  void releaseBeforeRedeemWritesTombstone() {
    assertThat(service.release(reservationId)).containsEntry("status", "released");
    verify(redemptions).insertTombstone(reservationId);
  }

  @Test
  void orderPlacedConfirmsWithOrderInfo() {
    CouponRedemption r = row(Status.reserved, null);
    UUID orderId = UUID.randomUUID();
    Instant at = Instant.parse("2026-12-01T10:00:00Z");

    service.onOrderPlaced(reservationId, couponId, userId, new OrderRef(orderId, "ORD-20261201-ABCDE", at));

    assertThat(r.getStatus()).isEqualTo(Status.confirmed);
    assertThat(r.getOrderId()).isEqualTo(orderId);
    assertThat(r.getOrderCode()).isEqualTo("ORD-20261201-ABCDE");
    assertThat(r.getOrderCreatedAt()).isEqualTo(at);
    verify(coupons, never()).incrementUsed(any());
  }

  @Test
  void orderPlacedAfterTimeoutReleaseReacquiresUse() {
    CouponRedemption r = row(Status.released, null);
    service.onOrderPlaced(reservationId, couponId, userId, new OrderRef(UUID.randomUUID(), "ORD-1", Instant.now()));
    assertThat(r.getStatus()).isEqualTo(Status.confirmed);
    verify(coupons).incrementUsed(couponId);
  }

  @Test
  void orderPlacedWithoutCouponIsIgnored() {
    service.onOrderPlaced(reservationId, null, userId, null);
    verify(redemptions, never()).findForUpdate(any());
  }

  @Test
  void cancelOfOrderHoldingCouponReleases() {
    UUID orderId = UUID.randomUUID();
    CouponRedemption r = row(Status.confirmed, orderId);
    service.onOrderCancelled(reservationId, orderId, couponId);
    assertThat(r.getStatus()).isEqualTo(Status.released);
    verify(coupons).decrementUsed(couponId);
  }

  @Test
  void cancelOfOtherSplitOrderKeepsCoupon() {
    CouponRedemption r = row(Status.confirmed, UUID.randomUUID());
    service.onOrderCancelled(reservationId, UUID.randomUUID(), couponId);
    assertThat(r.getStatus()).isEqualTo(Status.confirmed);
    verify(coupons, never()).decrementUsed(any());
  }

  @Test
  void cancelledTwiceReleasesOnce() {
    UUID orderId = UUID.randomUUID();
    row(Status.released, orderId);
    service.onOrderCancelled(reservationId, orderId, couponId);
    verify(coupons, never()).decrementUsed(any());
  }

  @Test
  void expireOnlyTouchesReserved() {
    row(Status.confirmed, UUID.randomUUID());
    assertThat(service.expire(reservationId)).isFalse();
    CouponRedemption r = row(Status.reserved, null);
    assertThat(service.expire(reservationId)).isTrue();
    assertThat(r.getStatus()).isEqualTo(Status.released);
  }
}
