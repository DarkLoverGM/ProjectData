package vn.shopnova.coupon.coupon;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.coupon.coupon.CouponDtos.CreateCouponDto;
import vn.shopnova.coupon.coupon.CouponDtos.SaveCouponDto;
import vn.shopnova.coupon.coupon.CouponDtos.UpdateCouponDto;
import vn.shopnova.coupon.coupon.CouponDtos.ValidateCouponDto;
import vn.shopnova.coupon.coupon.CouponViews.AvailableCoupon;
import vn.shopnova.coupon.coupon.CouponViews.ValidateResult;
import vn.shopnova.coupon.coupon.CouponViews.WalletCoupon;

@RestController
@RequestMapping("/api/coupons")
public class CouponController {

  private final CouponService service;

  public CouponController(CouponService service) {
    this.service = service;
  }

  @Public
  @GetMapping("/available")
  public List<AvailableCoupon> available(@CurrentUser AuthUser viewer) {
    return service.findAvailable(viewer == null ? null : viewer.id());
  }

  /** Kho voucher của tôi: mã đã lưu + mã đã dùng, kèm trạng thái */
  @GetMapping("/wallet")
  public List<WalletCoupon> wallet(@CurrentUser AuthUser user) {
    return service.getWallet(user.id());
  }

  /** Lưu mã vào kho bằng mã code */
  @PostMapping("/wallet")
  @ResponseStatus(HttpStatus.CREATED)
  public WalletCoupon saveToWallet(@CurrentUser AuthUser user, @Valid @RequestBody SaveCouponDto dto) {
    return service.saveToWallet(user.id(), dto.code());
  }

  @DeleteMapping("/wallet/{couponId}")
  public Map<String, Object> removeFromWallet(@CurrentUser AuthUser user, @PathVariable UUID couponId) {
    return service.removeFromWallet(user.id(), couponId);
  }

  @Public
  @PostMapping("/validate")
  public ValidateResult validate(@Valid @RequestBody ValidateCouponDto dto, @CurrentUser AuthUser viewer) {
    return service.validateCoupon(dto.code(), dto.orderAmount(), viewer == null ? null : viewer.id());
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/trash")
  public List<Coupon> findTrash() {
    return service.findTrash();
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping
  public List<Coupon> findAll() {
    return service.findAll();
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/{id}")
  public Coupon findOne(@PathVariable UUID id) {
    return service.findOne(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Coupon create(@Valid @RequestBody CreateCouponDto dto) {
    return service.create(dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}")
  public Coupon update(@PathVariable UUID id, @Valid @RequestBody UpdateCouponDto dto) {
    return service.update(id, dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @DeleteMapping("/{id}")
  public Map<String, Object> remove(@PathVariable UUID id) {
    return service.remove(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/restore")
  public Coupon restore(@PathVariable UUID id) {
    return service.restore(id);
  }

  @Roles({Roles.ADMIN})
  @DeleteMapping("/{id}/permanent")
  public Map<String, Object> forceRemove(@PathVariable UUID id) {
    return service.forceRemove(id);
  }
}
