package vn.shopnova.coupon.assistant;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.coupon.coupon.Coupon;
import vn.shopnova.coupon.coupon.CouponService;
import vn.shopnova.coupon.coupon.CouponViews.ValidateResult;
import vn.shopnova.coupon.redemption.CouponRedemptionRepository;

/**
 * Mã giảm giá cho các công cụ của trợ lý AI (port từ order-service v1 / {@code AssistantTools} NestJS).
 * Kiểm tra mã dùng đúng {@link CouponService#validateCoupon} của hệ thống; "đã dùng" tính từ
 * {@code coupon_redemption} reserved/confirmed của user (CONTRACTS.md §4).
 */
@Service
public class AssistantCouponService {

  private static final Logger log = LoggerFactory.getLogger(AssistantCouponService.class);

  private final AssistantCouponQueries queries;
  private final CouponService coupons;
  private final CouponRedemptionRepository redemptions;

  public AssistantCouponService(
      AssistantCouponQueries queries, CouponService coupons, CouponRedemptionRepository redemptions) {
    this.queries = queries;
    this.coupons = coupons;
    this.redemptions = redemptions;
  }

  /** Số như {@code Number(x)} bên NestJS: 300000 chứ không phải 300000.00. */
  static Number num(BigDecimal v) {
    if (v == null) return null;
    BigDecimal s = v.stripTrailingZeros();
    if (s.scale() <= 0) return s.longValue();
    return v.doubleValue();
  }

  private static String plain(BigDecimal v) {
    return v.stripTrailingZeros().toPlainString();
  }

  private List<Coupon> activeCoupons() {
    return queries.findActive(Instant.now(), PageRequest.of(0, 20));
  }

  /** Công cụ list_active_coupons. */
  @Transactional(readOnly = true)
  public Map<String, Object> listActiveCoupons(UUID userId, Double orderAmount) {
    List<Coupon> items = activeCoupons();
    if (orderAmount != null) {
      items =
          items.stream()
              .filter(c -> (c.getMinOrderAmount() == null ? 0 : c.getMinOrderAmount().doubleValue()) <= orderAmount)
              .toList();
    }
    Set<UUID> usedIds = new HashSet<>();
    if (userId != null && !items.isEmpty()) {
      redemptions.findActiveByUser(userId).forEach(r -> usedIds.add(r.getCouponId()));
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (Coupon c : items) out.add(describe(c, userId, usedIds));
    Map<String, Object> res = new LinkedHashMap<>();
    res.put("items", out);
    res.put("rule", "Mỗi đơn chỉ 1 mã; mỗi tài khoản dùng mỗi mã 1 lần; mã tính trên tổng tạm tính của cả giỏ.");
    return res;
  }

  static Map<String, Object> describe(Coupon c, UUID userId, Set<UUID> usedIds) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("code", c.getCode());
    m.put("description", c.getDescription());
    String discount =
        c.getDiscountType() == Coupon.DiscountType.percent
            ? plain(c.getDiscountValue()) + "%"
                + (c.getMaxDiscountAmount() != null ? " (tối đa " + plain(c.getMaxDiscountAmount()) + "đ)" : "")
            : plain(c.getDiscountValue()) + "đ";
    m.put("discount", discount);
    m.put("minOrderAmount", num(c.getMinOrderAmount() == null ? BigDecimal.ZERO : c.getMinOrderAmount()));
    m.put("endDate", c.getEndDate());
    m.put("remainingUses", c.getUsageLimit() == null ? "không giới hạn" : c.getUsageLimit() - c.getUsedCount());
    m.put("alreadyUsedByYou", userId != null ? (Object) usedIds.contains(c.getId()) : "unknown (chưa đăng nhập)");
    return m;
  }

  /**
   * Thử từng mã bằng đúng logic validate của hệ thống (kể cả "đã dùng rồi"). codes rỗng = thử mọi mã
   * đang hiệu lực. Kết quả giữ thứ tự mã. Không mở transaction bao ngoài: validateCoupon ném lỗi sẽ
   * đánh dấu rollback-only cả transaction chung.
   */
  public List<Map<String, Object>> evaluateCoupons(List<String> codes, BigDecimal orderAmount, UUID userId) {
    List<String> list =
        codes == null || codes.isEmpty() ? activeCoupons().stream().map(Coupon::getCode).toList() : codes;
    List<Map<String, Object>> out = new ArrayList<>();
    for (String code : list) {
      Map<String, Object> m = new LinkedHashMap<>();
      try {
        ValidateResult r = coupons.validateCoupon(code, orderAmount, userId == null ? null : userId.toString());
        m.put("code", r.coupon().getCode());
        m.put("valid", true);
        m.put("discountAmount", num(r.discountAmount()));
      } catch (ApiException e) {
        m.put("code", code.toUpperCase());
        m.put("valid", false);
        m.put("discountAmount", 0);
        m.put("reason", e.getMessage());
      } catch (RuntimeException e) {
        log.warn("Không kiểm tra được mã {}: {}", code, e.getMessage());
        m.put("code", code.toUpperCase());
        m.put("valid", false);
        m.put("discountAmount", 0);
        m.put("reason", "Không kiểm tra được");
      }
      out.add(m);
    }
    return out;
  }
}
