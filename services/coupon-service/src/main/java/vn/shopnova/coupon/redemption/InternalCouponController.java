package vn.shopnova.coupon.redemption;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.coupon.coupon.Coupon;
import vn.shopnova.coupon.coupon.CouponRepository;
import vn.shopnova.coupon.redemption.RedemptionService.RedeemResult;

/** API nội bộ của coupon-service (docs/CONTRACTS.md §3), bảo vệ bằng header X-Internal-Token. */
@RestController
@RequestMapping("/internal/coupons")
public class InternalCouponController {

  public record RedeemRequest(
      @NotNull UUID reservationId,
      @NotNull @Size(min = 1, max = 50) String code,
      @NotNull @DecimalMin("0") BigDecimal orderAmount,
      UUID userId) {}

  public record ReleaseRequest(@NotNull UUID reservationId) {}

  public record BatchRequest(@NotNull List<UUID> ids) {}

  private final RedemptionService redemptions;
  private final CouponRepository coupons;

  public InternalCouponController(RedemptionService redemptions, CouponRepository coupons) {
    this.redemptions = redemptions;
    this.coupons = coupons;
  }

  /** Saga bước 4: kiểm tra + giữ 1 lượt dùng mã. Lỗi kiểm tra → 400 cùng thông báo như /api/coupons/validate. */
  @PostMapping("/redeem")
  @ResponseStatus(HttpStatus.OK)
  public RedeemResult redeem(@Valid @RequestBody RedeemRequest req) {
    return redemptions.redeem(req.reservationId(), req.code(), req.orderAmount(), req.userId());
  }

  /** Bù trừ saga: trả lượt dùng (idempotent). */
  @PostMapping("/release")
  @ResponseStatus(HttpStatus.OK)
  public Map<String, Object> release(@Valid @RequestBody ReleaseRequest req) {
    return redemptions.release(req.reservationId());
  }

  /** Coupon theo lô, kể cả đã xóa mềm (order.coupon). id không tồn tại bị bỏ qua. */
  @PostMapping("/batch")
  @ResponseStatus(HttpStatus.OK)
  @Transactional(readOnly = true)
  public List<Coupon> batch(@Valid @RequestBody BatchRequest req) {
    if (req.ids().isEmpty()) return List.of();
    return coupons.findAllIncludingDeleted(req.ids());
  }
}
