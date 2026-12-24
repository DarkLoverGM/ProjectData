package vn.shopnova.coupon.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.coupon.coupon.Coupon;
import vn.shopnova.coupon.coupon.CouponService;
import vn.shopnova.coupon.coupon.CouponViews.ValidateResult;
import vn.shopnova.coupon.redemption.CouponRedemptionRepository;

class AssistantCouponServiceTest {

  static Coupon coupon(String code, Coupon.DiscountType type, String value, String max, Integer limit, int used) {
    Coupon c = new Coupon();
    c.setId(UUID.randomUUID());
    c.setCode(code);
    c.setDiscountType(type);
    c.setDiscountValue(new BigDecimal(value));
    c.setMaxDiscountAmount(max == null ? null : new BigDecimal(max));
    c.setMinOrderAmount(new BigDecimal("100000.00"));
    c.setUsageLimit(limit);
    c.setUsedCount(used);
    return c;
  }

  @Test
  void describesDiscountRemainingUsesAndUsageByUser() {
    Coupon pct = coupon("SALE10", Coupon.DiscountType.percent, "10.00", "50000.00", 100, 40);
    UUID user = UUID.randomUUID();
    Map<String, Object> m = AssistantCouponService.describe(pct, user, Set.of(pct.getId()));
    assertThat(m)
        .containsEntry("discount", "10% (tối đa 50000đ)")
        .containsEntry("minOrderAmount", 100000L)
        .containsEntry("remainingUses", 60)
        .containsEntry("alreadyUsedByYou", true);
    Map<String, Object> guest =
        AssistantCouponService.describe(coupon("FIX", Coupon.DiscountType.fixed, "20000", null, null, 0), null, Set.of());
    assertThat(guest)
        .containsEntry("discount", "20000đ")
        .containsEntry("remainingUses", "không giới hạn")
        .containsEntry("alreadyUsedByYou", "unknown (chưa đăng nhập)");
  }

  @Test
  void evaluatesEachCodeWithTheSystemValidationAndKeepsOrder() {
    CouponService coupons = mock(CouponService.class);
    AssistantCouponService service =
        new AssistantCouponService(mock(AssistantCouponQueries.class), coupons, mock(CouponRedemptionRepository.class));
    Coupon ok = coupon("OK", Coupon.DiscountType.fixed, "20000", null, null, 0);
    when(coupons.validateCoupon(eq("ok"), any(), any())).thenReturn(new ValidateResult(ok, new BigDecimal("20000.00")));
    when(coupons.validateCoupon(eq("old"), any(), any())).thenThrow(ApiException.badRequest("Mã giảm giá đã hết hạn"));
    when(coupons.validateCoupon(eq("boom"), any(), any())).thenThrow(new IllegalStateException("db"));

    List<Map<String, Object>> out =
        service.evaluateCoupons(List.of("ok", "old", "boom"), new BigDecimal("300000"), UUID.randomUUID());

    assertThat(out.get(0)).containsEntry("code", "OK").containsEntry("valid", true).containsEntry("discountAmount", 20000L);
    assertThat(out.get(1)).containsEntry("code", "OLD").containsEntry("valid", false)
        .containsEntry("reason", "Mã giảm giá đã hết hạn");
    assertThat(out.get(2)).containsEntry("code", "BOOM").containsEntry("reason", "Không kiểm tra được");
  }
}
