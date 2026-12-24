package vn.shopnova.coupon.coupon;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.coupon.client.ShopClient;
import vn.shopnova.coupon.coupon.CouponDtos.CouponFields;
import vn.shopnova.coupon.coupon.CouponDtos.CreateCouponDto;
import vn.shopnova.coupon.coupon.CouponDtos.UpdateCouponDto;
import vn.shopnova.coupon.coupon.CouponRules.WalletStatus;
import vn.shopnova.coupon.coupon.CouponViews.AvailableCoupon;
import vn.shopnova.coupon.coupon.CouponViews.CouponWithShop;
import vn.shopnova.coupon.coupon.CouponViews.UsedOrder;
import vn.shopnova.coupon.coupon.CouponViews.ValidateResult;
import vn.shopnova.coupon.coupon.CouponViews.WalletCoupon;
import vn.shopnova.coupon.redemption.CouponRedemption;
import vn.shopnova.coupon.redemption.CouponRedemptionRepository;

@Service
public class CouponService {

  private final CouponRepository coupons;
  private final UserCouponRepository userCoupons;
  private final CouponRedemptionRepository redemptions;
  private final ShopClient shops;

  public CouponService(CouponRepository coupons, UserCouponRepository userCoupons,
      CouponRedemptionRepository redemptions, ShopClient shops) {
    this.coupons = coupons;
    this.userCoupons = userCoupons;
    this.redemptions = redemptions;
    this.shops = shops;
  }

  @Transactional(readOnly = true)
  public List<Coupon> findAll() {
    return coupons.findAllActive();
  }

  @Transactional(readOnly = true)
  public List<AvailableCoupon> findAvailable(String userId) {
    Instant now = Instant.now();
    List<Coupon> list = coupons.findAllEnabled();
    Set<UUID> used = new HashSet<>();
    Set<UUID> saved = new HashSet<>();
    if (userId != null) {
      UUID uid = UUID.fromString(userId);
      redemptions.findActiveByUser(uid).forEach(r -> used.add(r.getCouponId()));
      userCoupons.findByUserId(uid).forEach(s -> saved.add(s.getCouponId()));
    }
    return list.stream()
        .filter(c -> CouponRules.state(c, now) == WalletStatus.usable)
        .map(c -> new AvailableCoupon(c, used.contains(c.getId()), saved.contains(c.getId())))
        .toList();
  }

  /**
   * Kho voucher: mã đã lưu + mã đã dùng (redemption reserved/confirmed — tương đương "đơn chưa hủy" của
   * NestJS), kể cả chưa từng lưu, kể cả mã đã xóa mềm.
   */
  @Transactional(readOnly = true)
  public List<WalletCoupon> getWallet(String userId) {
    UUID uid = UUID.fromString(userId);
    Instant now = Instant.now();
    // Mới nhất trước → putIfAbsent giữ lượt dùng gần nhất của mỗi mã
    Map<UUID, CouponRedemption> usedBy = new LinkedHashMap<>();
    for (CouponRedemption r : redemptions.findActiveByUser(uid)) {
      if (r.getCouponId() != null) usedBy.putIfAbsent(r.getCouponId(), r);
    }
    Map<UUID, Instant> savedAt = new LinkedHashMap<>();
    userCoupons.findByUserId(uid).forEach(s -> savedAt.put(s.getCouponId(), s.getCreatedAt()));
    Set<UUID> ids = new LinkedHashSet<>(savedAt.keySet());
    ids.addAll(usedBy.keySet());
    if (ids.isEmpty()) return List.of();

    List<Coupon> list = coupons.findAllIncludingDeleted(ids);
    Map<UUID, JsonNode> shopById = loadShops(list);
    List<WalletCoupon> out = new ArrayList<>();
    Map<UUID, Instant> sortKeys = new HashMap<>();
    for (Coupon c : list) {
      CouponRedemption used = usedBy.get(c.getId());
      WalletStatus status = used != null ? WalletStatus.used : CouponRules.state(c, now);
      WalletCoupon w = new WalletCoupon(withShop(c, shopById), savedAt.get(c.getId()), status, usedOrder(used));
      sortKeys.put(c.getId(), sortKey(w, used));
      out.add(w);
    }
    out.sort(Comparator.comparing((WalletCoupon w) -> sortKeys.get(w.coupon().coupon().getId())).reversed());
    return out;
  }

  /**
   * {@code usedOrder {id, orderCode, createdAt}} của lượt dùng; null khi lượt dùng còn đang "reserved"
   * (saga đặt hàng chưa xong, chưa có đơn) — trạng thái vẫn là {@code used}.
   */
  static UsedOrder usedOrder(CouponRedemption r) {
    if (r == null || r.getOrderId() == null) return null;
    return new UsedOrder(r.getOrderId(), r.getOrderCode(), r.getOrderCreatedAt());
  }

  private static Instant sortKey(WalletCoupon w, CouponRedemption used) {
    if (used != null && used.usedAt() != null) return used.usedAt();
    if (w.savedAt() != null) return w.savedAt();
    return w.coupon().coupon().getCreatedAt();
  }

  @Transactional
  public WalletCoupon saveToWallet(String userId, String code) {
    UUID uid = UUID.fromString(userId);
    Coupon coupon = coupons.findActiveByCode(code.trim().toUpperCase()).orElse(null);
    if (coupon == null || !coupon.getIsActive()) {
      throw ApiException.notFound("Mã giảm giá không tồn tại hoặc đã tắt");
    }
    WalletStatus state = CouponRules.state(coupon, Instant.now());
    if (state == WalletStatus.expired) throw ApiException.badRequest("Mã giảm giá đã hết hạn");
    if (state == WalletStatus.exhausted) throw ApiException.badRequest("Mã giảm giá đã hết lượt sử dụng");
    List<CouponRedemption> used = redemptions.findActiveByUserAndCoupon(uid, coupon.getId());
    if (!used.isEmpty()) {
      String orderCode = used.get(0).getOrderCode();
      throw ApiException.badRequest(orderCode != null
          ? "Bạn đã dùng mã \"" + coupon.getCode() + "\" ở đơn " + orderCode
          : "Bạn đã sử dụng mã giảm giá \"" + coupon.getCode() + "\" rồi");
    }
    userCoupons.insertIgnore(uid, coupon.getId());
    UserCoupon row = userCoupons.findByUserIdAndCouponId(uid, coupon.getId()).orElseThrow();
    return new WalletCoupon(withShop(coupon, loadShops(List.of(coupon))), row.getCreatedAt(), state, null);
  }

  @Transactional
  public Map<String, Object> removeFromWallet(String userId, UUID couponId) {
    int affected = userCoupons.deleteByUserIdAndCouponId(UUID.fromString(userId), couponId);
    if (affected == 0) throw ApiException.notFound("Mã này không có trong kho của bạn");
    return Map.of("success", true);
  }

  @Transactional(readOnly = true)
  public Coupon findOne(UUID id) {
    return coupons.findActiveById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy mã giảm giá"));
  }

  /**
   * Kiểm tra mã và tính số tiền giảm. userId != null thì kiểm tra người dùng đã dùng mã chưa
   * (redemption reserved/confirmed — mỗi người 1 lần). Dùng cho cả POST /api/coupons/validate và
   * POST /internal/coupons/redeem (cùng thông báo lỗi).
   */
  @Transactional(readOnly = true)
  public ValidateResult validateCoupon(String code, BigDecimal orderAmount, String userId) {
    return check(code, orderAmount, userId);
  }

  /** Thân của {@link #validateCoupon} — chạy trong transaction của người gọi (redeem khóa ghi). */
  public ValidateResult check(String code, BigDecimal orderAmount, String userId) {
    String normalized = code.trim().toUpperCase();
    Coupon coupon = coupons.findActiveByCode(normalized).orElse(null);
    if (coupon == null || !coupon.getIsActive()) {
      throw ApiException.badRequest("Mã giảm giá không tồn tại hoặc đã tắt");
    }
    Instant now = Instant.now();
    // Thứ tự kiểm tra như bản NestJS: thời gian, lượt dùng, đã dùng chưa, đơn tối thiểu
    if (coupon.getStartDate() != null && coupon.getStartDate().isAfter(now)) {
      throw ApiException.badRequest("Mã giảm giá chưa tới thời gian áp dụng");
    }
    if (coupon.getEndDate() != null && coupon.getEndDate().isBefore(now)) {
      throw ApiException.badRequest("Mã giảm giá đã hết hạn");
    }
    if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
      throw ApiException.badRequest("Mã giảm giá đã hết lượt sử dụng");
    }
    if (userId != null
        && !redemptions.findActiveByUserAndCoupon(UUID.fromString(userId), coupon.getId()).isEmpty()) {
      throw ApiException.badRequest("Bạn đã sử dụng mã giảm giá \"" + coupon.getCode() + "\" rồi");
    }
    return new ValidateResult(coupon, CouponRules.discountFor(coupon, orderAmount, now));
  }

  @Transactional
  public Coupon create(CreateCouponDto dto) {
    String code = dto.getCode().trim().toUpperCase();
    if (coupons.existsByCode(code)) throw ApiException.conflict("Mã giảm giá đã tồn tại");
    Coupon c = new Coupon();
    apply(c, dto);
    c.setCode(code);
    c.setStartDate(CouponDtos.parseDate("startDate", dto.getStartDate()));
    c.setEndDate(CouponDtos.parseDate("endDate", dto.getEndDate()));
    return coupons.saveAndFlush(c);
  }

  @Transactional
  public Coupon update(UUID id, UpdateCouponDto dto) {
    Coupon existing = findOne(id);
    String code = dto.getCode() != null && !dto.getCode().isEmpty()
        ? dto.getCode().trim().toUpperCase() : existing.getCode();
    if (!code.equals(existing.getCode()) && coupons.existsByCode(code)) {
      throw ApiException.conflict("Mã giảm giá đã tồn tại");
    }
    Instant start = dto.getStartDate() != null && !dto.getStartDate().isEmpty()
        ? CouponDtos.parseDate("startDate", dto.getStartDate()) : existing.getStartDate();
    Instant end = dto.getEndDate() != null && !dto.getEndDate().isEmpty()
        ? CouponDtos.parseDate("endDate", dto.getEndDate()) : existing.getEndDate();
    apply(existing, dto);
    existing.setCode(code);
    existing.setStartDate(start);
    existing.setEndDate(end);
    coupons.saveAndFlush(existing);
    return existing;
  }

  /** Gán các field client có gửi (giống spread {...dto}). */
  private static void apply(Coupon c, CouponFields dto) {
    if (dto.has("description")) c.setDescription(dto.getDescription());
    if (dto.has("discountType") && dto.getDiscountType() != null) {
      c.setDiscountType(Coupon.DiscountType.valueOf(dto.getDiscountType()));
    }
    if (dto.has("discountValue") && dto.getDiscountValue() != null) c.setDiscountValue(dto.getDiscountValue());
    if (dto.has("minOrderAmount")) {
      c.setMinOrderAmount(dto.getMinOrderAmount() == null ? BigDecimal.ZERO : dto.getMinOrderAmount());
    }
    if (dto.has("maxDiscountAmount")) c.setMaxDiscountAmount(dto.getMaxDiscountAmount());
    if (dto.has("usageLimit")) c.setUsageLimit(dto.getUsageLimit());
    if (dto.has("isActive") && dto.getIsActive() != null) c.setIsActive(dto.getIsActive());
  }

  /** Xóa mềm: chỉ đánh dấu deletedAt, có thể khôi phục. */
  @Transactional
  public Map<String, Object> remove(UUID id) {
    Coupon c = findOne(id);
    c.setDeletedAt(Instant.now());
    return Map.of("success", true);
  }

  @Transactional(readOnly = true)
  public List<Coupon> findTrash() {
    return coupons.findTrash();
  }

  private Coupon findDeleted(UUID id) {
    return coupons.findDeletedById(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy mã giảm giá trong thùng rác"));
  }

  @Transactional
  public Coupon restore(UUID id) {
    Coupon c = findDeleted(id);
    c.setDeletedAt(null);
    coupons.saveAndFlush(c);
    return c;
  }

  /**
   * Xóa vĩnh viễn (chỉ bản ghi trong thùng rác). Như ON DELETE CASCADE: user_coupon + coupon_redemption
   * của mã bị xóa theo. orders.couponId nằm ở order_db (service khác) nên giữ nguyên; order-service
   * trả {@code coupon: null} vì /internal/coupons/batch không còn mã này.
   */
  @Transactional
  public Map<String, Object> forceRemove(UUID id) {
    Coupon c = findDeleted(id);
    redemptions.deleteByCoupon(c.getId());
    coupons.deleteWalletEntries(c.getId());
    coupons.delete(c);
    return Map.of("success", true);
  }

  // ---------------------------------------------------------------------------------------------

  private CouponWithShop withShop(Coupon c, Map<UUID, JsonNode> shops) {
    return new CouponWithShop(c, c.getShopId() == null ? null : shops.get(c.getShopId()));
  }

  /** Shop của các voucher shop: 1 lời gọi batch shop-service (có cache Redis), lỗi → shop = null. */
  private Map<UUID, JsonNode> loadShops(List<Coupon> list) {
    Set<UUID> shopIds = new LinkedHashSet<>();
    for (Coupon c : list) if (c.getShopId() != null) shopIds.add(c.getShopId());
    return shops.findShops(shopIds);
  }
}
