package vn.shopnova.coupon.coupon;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.util.Locale;
import vn.shopnova.common.error.ApiException;

/** Logic thuần của mã giảm giá (không đụng DB) — dễ unit test. */
public final class CouponRules {

  private CouponRules() {}

  /** Trạng thái của một mã trong kho voucher. */
  public enum WalletStatus { usable, upcoming, used, expired, exhausted, disabled }

  /** Lý do mã không dùng được lúc này (bỏ qua việc người dùng đã dùng hay chưa). */
  public static WalletStatus state(Coupon c, Instant now) {
    if (!c.getIsActive() || c.getDeletedAt() != null) return WalletStatus.disabled;
    if (c.getEndDate() != null && c.getEndDate().isBefore(now)) return WalletStatus.expired;
    if (c.getUsageLimit() != null && c.getUsedCount() >= c.getUsageLimit()) return WalletStatus.exhausted;
    if (c.getStartDate() != null && c.getStartDate().isAfter(now)) return WalletStatus.upcoming;
    return WalletStatus.usable;
  }

  /**
   * Kiểm tra thời gian/lượt dùng/đơn tối thiểu rồi tính số tiền giảm (làm tròn như Math.round).
   * Không kiểm tra "người dùng đã dùng mã chưa" (cần DB) — CouponService làm trước khi gọi.
   */
  public static BigDecimal discountFor(Coupon coupon, BigDecimal orderAmount, Instant now) {
    if (coupon.getStartDate() != null && coupon.getStartDate().isAfter(now)) {
      throw ApiException.badRequest("Mã giảm giá chưa tới thời gian áp dụng");
    }
    if (coupon.getEndDate() != null && coupon.getEndDate().isBefore(now)) {
      throw ApiException.badRequest("Mã giảm giá đã hết hạn");
    }
    if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
      throw ApiException.badRequest("Mã giảm giá đã hết lượt sử dụng");
    }
    BigDecimal minOrder = coupon.getMinOrderAmount() == null ? BigDecimal.ZERO : coupon.getMinOrderAmount();
    if (orderAmount.compareTo(minOrder) < 0) {
      throw ApiException.badRequest(
          "Đơn hàng tối thiểu " + formatVnd(minOrder) + "đ để dùng mã này");
    }
    return computeDiscount(coupon, orderAmount);
  }

  /** Chỉ phần tính toán: % có trần maxDiscountAmount, không vượt quá giá trị đơn, làm tròn. */
  public static BigDecimal computeDiscount(Coupon coupon, BigDecimal orderAmount) {
    BigDecimal value = coupon.getDiscountValue() == null ? BigDecimal.ZERO : coupon.getDiscountValue();
    BigDecimal discount;
    if (coupon.getDiscountType() == Coupon.DiscountType.percent) {
      discount = orderAmount.multiply(value).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
      if (coupon.getMaxDiscountAmount() != null) {
        discount = discount.min(coupon.getMaxDiscountAmount());
      }
    } else {
      discount = value;
    }
    discount = discount.min(orderAmount);
    return roundHalfUp(discount);
  }

  /** Math.round của JS cho số không âm. */
  public static BigDecimal roundHalfUp(BigDecimal v) {
    return v.setScale(0, RoundingMode.HALF_UP);
  }

  /** Giống Number.toLocaleString('vi-VN'): 1234567.5 → "1.234.567,5". */
  public static String formatVnd(BigDecimal amount) {
    DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.ROOT);
    sym.setGroupingSeparator('.');
    sym.setDecimalSeparator(',');
    DecimalFormat f = new DecimalFormat("#,##0.###", sym);
    f.setRoundingMode(RoundingMode.HALF_EVEN);
    return f.format(amount);
  }
}
