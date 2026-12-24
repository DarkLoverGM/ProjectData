package vn.shopnova.coupon.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** API nội bộ cho assistant-service (CONTRACTS.md §3 — coupon / assistant). */
@RestController
@RequestMapping("/internal/assistant/coupons")
public class InternalAssistantCouponController {

  private final AssistantCouponService service;

  public InternalAssistantCouponController(AssistantCouponService service) {
    this.service = service;
  }

  /** list_active_coupons: mã đang hiệu lực (tối đa 20), kèm alreadyUsedByYou nếu có userId. */
  @GetMapping
  public Map<String, Object> coupons(
      @RequestParam(required = false) UUID userId, @RequestParam(required = false) Double orderAmount) {
    return service.listActiveCoupons(userId, orderAmount);
  }

  public record EvaluateBody(
      @Size(max = 20) List<@NotNull String> codes, @NotNull BigDecimal orderAmount, UUID userId) {}

  /** Thử nhiều mã cho 1 tạm tính (estimate_checkout / apply_coupon). codes rỗng = mọi mã đang hiệu lực. */
  @PostMapping("/evaluate")
  @ResponseStatus(HttpStatus.OK)
  public List<Map<String, Object>> evaluate(@Valid @RequestBody EvaluateBody body) {
    return service.evaluateCoupons(body.codes(), body.orderAmount(), body.userId());
  }
}
