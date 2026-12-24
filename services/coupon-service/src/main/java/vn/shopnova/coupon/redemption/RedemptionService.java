package vn.shopnova.coupon.redemption;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.coupon.coupon.Coupon;
import vn.shopnova.coupon.coupon.CouponRepository;
import vn.shopnova.coupon.coupon.CouponRules;
import vn.shopnova.coupon.coupon.CouponService;
import vn.shopnova.coupon.coupon.CouponViews.ValidateResult;
import vn.shopnova.coupon.redemption.CouponRedemption.Status;

/**
 * Lượt dùng mã trong saga đặt hàng (docs/CONTRACTS.md §3, §4, §6):
 * <ul>
 *   <li>{@link #redeem}: bước 4 của saga — kiểm tra như validateCoupon, usedCount++ và ghi redemption
 *       {@code reserved} trong 1 transaction; idempotent theo reservationId.</li>
 *   <li>{@link #release}: bù trừ saga — {@code reserved → released}, usedCount−− (idempotent).</li>
 *   <li>{@link #onOrderPlaced} / {@link #onOrderCancelled}: xử lý sự kiện của order-service.</li>
 *   <li>{@link #expire}: job dọn lượt {@code reserved} treo (order-service chết giữa saga).</li>
 * </ul>
 * Mọi thao tác khóa dòng redemption ({@code SELECT ... FOR UPDATE}) nên chạy song song vẫn không cộng/trừ lượt 2 lần.
 */
@Service
public class RedemptionService {

  private static final Logger log = LoggerFactory.getLogger(RedemptionService.class);

  static final String ALREADY_RELEASED = "Lượt dùng mã giảm giá của giao dịch này đã được hoàn trả";

  private final CouponRedemptionRepository redemptions;
  private final CouponRepository coupons;
  private final CouponService couponService;

  public RedemptionService(CouponRedemptionRepository redemptions, CouponRepository coupons,
      CouponService couponService) {
    this.redemptions = redemptions;
    this.coupons = coupons;
    this.couponService = couponService;
  }

  /** Kết quả redeem: {@code {couponId, code, discountAmount}}. */
  public record RedeemResult(UUID couponId, String code, BigDecimal discountAmount) {}

  /** Thông tin đơn (đơn tách) đang giữ mã, lấy từ payload order.placed. */
  public record OrderRef(UUID id, String orderCode, Instant createdAt) {}

  @Transactional
  public RedeemResult redeem(UUID reservationId, String code, BigDecimal orderAmount, UUID userId) {
    Optional<CouponRedemption> existing = redemptions.findForUpdate(reservationId);
    if (existing.isPresent()) {
      CouponRedemption r = existing.get();
      if (!r.isActive()) throw ApiException.conflict(ALREADY_RELEASED);
      // Gọi lại (order-service retry sau timeout) → trả kết quả cũ, không trừ thêm lượt
      String savedCode = coupons.findById(r.getCouponId()).map(Coupon::getCode).orElse(code);
      BigDecimal saved = r.getDiscountAmount() == null ? BigDecimal.ZERO : CouponRules.roundHalfUp(r.getDiscountAmount());
      return new RedeemResult(r.getCouponId(), savedCode, saved);
    }
    ValidateResult v = couponService.check(code, orderAmount, userId == null ? null : userId.toString());
    Coupon coupon = v.coupon();
    // Điều kiện "còn lượt" nằm trong câu UPDATE → không vượt usageLimit kể cả khi chạy song song
    if (coupons.incrementUsedIfAvailable(coupon.getId()) == 0) {
      throw ApiException.badRequest("Mã giảm giá đã hết lượt sử dụng");
    }
    redemptions.saveAndFlush(
        new CouponRedemption(reservationId, coupon.getId(), userId, Status.reserved, v.discountAmount()));
    return new RedeemResult(coupon.getId(), coupon.getCode(), v.discountAmount());
  }

  /**
   * Bù trừ saga: chỉ lượt {@code reserved} mới được trả (đơn chưa tạo). Lượt {@code confirmed} (đơn đã tạo
   * thật) giữ nguyên — hủy đơn đi đường sự kiện order.cancelled. Chưa có redemption → ghi "bia mộ"
   * để redeem tới muộn (timeout mạng) bị từ chối.
   */
  @Transactional
  public Map<String, Object> release(UUID reservationId) {
    Optional<CouponRedemption> existing = redemptions.findForUpdate(reservationId);
    Status status;
    if (existing.isEmpty()) {
      redemptions.insertTombstone(reservationId);
      status = Status.released;
    } else {
      CouponRedemption r = existing.get();
      if (r.getStatus() == Status.reserved) releaseRow(r);
      status = r.getStatus();
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("reservationId", reservationId);
    out.put("status", status.name());
    return out;
  }

  /** Job dọn: lượt reserved quá hạn → released (cùng điều kiện khóa như release). */
  @Transactional
  public boolean expire(UUID reservationId) {
    CouponRedemption r = redemptions.findForUpdate(reservationId).orElse(null);
    if (r == null || r.getStatus() != Status.reserved) return false;
    releaseRow(r);
    return true;
  }

  /**
   * order.placed: lượt dùng → {@code confirmed} + thông tin đơn (cho usedOrder trong kho voucher).
   * Nếu lượt đã bị trả trước đó mà chưa gắn đơn (bù trừ nhầm khi commit mơ hồ / job dọn chạy khi
   * coupon-service xử lý sự kiện trễ) thì ghi nhận lại lượt dùng: đơn đã tồn tại là sự thật.
   */
  @Transactional
  public void onOrderPlaced(UUID reservationId, UUID couponId, UUID userId, OrderRef order) {
    if (couponId == null || reservationId == null) return;
    CouponRedemption r = redemptions.findForUpdate(reservationId).orElse(null);
    if (r == null) {
      if (!coupons.existsById(couponId)) return; // mã đã bị xóa vĩnh viễn
      coupons.incrementUsed(couponId);
      r = new CouponRedemption(reservationId, couponId, userId, Status.confirmed, null);
      log.warn("order.placed cho reservation {} chưa có redemption — ghi nhận lại lượt dùng mã {}",
          reservationId, couponId);
    } else if (r.getStatus() == Status.released) {
      if (r.getOrderId() != null) return; // đơn đã hủy
      if (!coupons.existsById(couponId)) return;
      coupons.incrementUsed(couponId);
      log.warn("order.placed cho reservation {} đã bị trả lượt — ghi nhận lại lượt dùng mã {}",
          reservationId, couponId);
    }
    if (r.getCouponId() == null) r.setCouponId(couponId);
    if (r.getUserId() == null) r.setUserId(userId);
    r.setStatus(Status.confirmed);
    if (order != null) {
      r.setOrderId(order.id());
      r.setOrderCode(order.orderCode());
      r.setOrderCreatedAt(order.createdAt());
    }
    redemptions.save(r);
  }

  /**
   * order.cancelled: chỉ trả lượt khi đơn bị hủy chính là đơn đang giữ mã (đơn tách khác cùng saga có
   * couponId = null nên bị bỏ qua ngay).
   */
  @Transactional
  public void onOrderCancelled(UUID reservationId, UUID orderId, UUID couponId) {
    if (couponId == null || reservationId == null || orderId == null) return;
    CouponRedemption r = redemptions.findForUpdate(reservationId).orElse(null);
    if (r == null || r.getStatus() == Status.released) return;
    if (r.getOrderId() != null && !r.getOrderId().equals(orderId)) return;
    if (r.getCouponId() != null && !r.getCouponId().equals(couponId)) return;
    if (r.getOrderId() == null) r.setOrderId(orderId);
    releaseRow(r);
  }

  private void releaseRow(CouponRedemption r) {
    r.setStatus(Status.released);
    redemptions.save(r);
    if (r.getCouponId() != null) coupons.decrementUsed(r.getCouponId()); // không xuống dưới 0
  }
}
