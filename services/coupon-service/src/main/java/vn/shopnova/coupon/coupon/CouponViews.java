package vn.shopnova.coupon.coupon;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public final class CouponViews {
  private CouponViews() {}

  /** Coupon kèm cờ của người xem (GET /coupons/available). */
  public record AvailableCoupon(@JsonUnwrapped Coupon coupon, boolean isUsedByMe, boolean isSavedByMe) {}

  /** Coupon kèm quan hệ shop (null = mã của Sàn) như relations: { shop: true }. */
  public record CouponWithShop(@JsonUnwrapped Coupon coupon, @JsonInclude(JsonInclude.Include.ALWAYS) JsonNode shop) {}

  public record UsedOrder(UUID id, String orderCode, Instant createdAt) {}

  /** Một mã trong kho voucher. */
  public record WalletCoupon(
      CouponWithShop coupon, Instant savedAt, CouponRules.WalletStatus status, UsedOrder usedOrder) {}

  public record ValidateResult(Coupon coupon, BigDecimal discountAmount) {}
}
