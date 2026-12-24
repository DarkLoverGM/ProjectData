package vn.shopnova.coupon.coupon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.shopnova.coupon.coupon.CouponRules.WalletStatus;

class CouponRulesTest {

  static final Instant NOW = Instant.parse("2026-06-01T00:00:00Z");

  static Coupon coupon(Coupon.DiscountType type, String value) {
    Coupon c = new Coupon();
    c.setCode("TEST");
    c.setDiscountType(type);
    c.setDiscountValue(new BigDecimal(value));
    return c;
  }

  @Test
  void percentDiscountWithCapAndRounding() {
    Coupon c = coupon(Coupon.DiscountType.percent, "10");
    assertThat(CouponRules.computeDiscount(c, new BigDecimal("123455"))).isEqualByComparingTo("12346"); // 12345.5 → làm tròn lên
    c.setMaxDiscountAmount(new BigDecimal("50000"));
    assertThat(CouponRules.computeDiscount(c, new BigDecimal("1000000"))).isEqualByComparingTo("50000");
  }

  @Test
  void fixedDiscountNeverExceedsOrderAmount() {
    Coupon c = coupon(Coupon.DiscountType.fixed, "100000");
    assertThat(CouponRules.computeDiscount(c, new BigDecimal("300000"))).isEqualByComparingTo("100000");
    assertThat(CouponRules.computeDiscount(c, new BigDecimal("60000"))).isEqualByComparingTo("60000");
  }

  @Test
  void discountForChecksDatesUsageAndMinimum() {
    Coupon c = coupon(Coupon.DiscountType.fixed, "10000");
    c.setMinOrderAmount(new BigDecimal("1500000"));
    assertThatThrownBy(() -> CouponRules.discountFor(c, new BigDecimal("100000"), NOW))
        .hasMessage("Đơn hàng tối thiểu 1.500.000đ để dùng mã này");

    c.setMinOrderAmount(BigDecimal.ZERO);
    c.setUsageLimit(3);
    c.setUsedCount(3);
    assertThatThrownBy(() -> CouponRules.discountFor(c, BigDecimal.TEN, NOW))
        .hasMessage("Mã giảm giá đã hết lượt sử dụng");

    c.setUsageLimit(null);
    c.setEndDate(NOW.minusSeconds(1));
    assertThatThrownBy(() -> CouponRules.discountFor(c, BigDecimal.TEN, NOW)).hasMessage("Mã giảm giá đã hết hạn");

    c.setEndDate(null);
    c.setStartDate(NOW.plusSeconds(60));
    assertThatThrownBy(() -> CouponRules.discountFor(c, BigDecimal.TEN, NOW))
        .hasMessage("Mã giảm giá chưa tới thời gian áp dụng");
  }

  @Test
  void walletStatusPriority() {
    Coupon c = coupon(Coupon.DiscountType.percent, "5");
    assertThat(CouponRules.state(c, NOW)).isEqualTo(WalletStatus.usable);

    c.setStartDate(NOW.plus(Duration.ofDays(1)));
    assertThat(CouponRules.state(c, NOW)).isEqualTo(WalletStatus.upcoming);

    c.setUsageLimit(1);
    c.setUsedCount(1);
    assertThat(CouponRules.state(c, NOW)).isEqualTo(WalletStatus.exhausted); // exhausted trước upcoming

    c.setEndDate(NOW.minusSeconds(1));
    assertThat(CouponRules.state(c, NOW)).isEqualTo(WalletStatus.expired); // expired trước exhausted

    c.setDeletedAt(NOW);
    assertThat(CouponRules.state(c, NOW)).isEqualTo(WalletStatus.disabled);
    c.setDeletedAt(null);
    c.setIsActive(false);
    assertThat(CouponRules.state(c, NOW)).isEqualTo(WalletStatus.disabled);
  }

  @Test
  void formatsLikeViVnLocale() {
    assertThat(CouponRules.formatVnd(new BigDecimal("530000.00"))).isEqualTo("530.000");
    assertThat(CouponRules.formatVnd(new BigDecimal("1234567.5"))).isEqualTo("1.234.567,5");
    assertThat(CouponRules.formatVnd(BigDecimal.ZERO)).isEqualTo("0");
  }

  @Test
  void parsesIsoDatesLikeJsDate() {
    assertThat(CouponDtos.parseDate("startDate", "2026-01-01")).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    assertThat(CouponDtos.parseDate("startDate", "2026-01-01T07:00:00+07:00"))
        .isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    assertThat(CouponDtos.parseDate("startDate", "2026-01-01T00:00:00.000Z"))
        .isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    assertThatThrownBy(() -> CouponDtos.parseDate("endDate", "hôm qua"))
        .hasMessage("endDate must be a valid ISO 8601 date string");
  }
}
