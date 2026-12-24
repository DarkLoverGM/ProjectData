package vn.shopnova.order.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.error.ApiException;

/** API nội bộ cho assistant-service (CONTRACTS.md §3 — order / assistant). */
@RestController
@RequestMapping("/internal/assistant/orders")
public class InternalAssistantOrderController {

  private final AssistantOrderService service;

  public InternalAssistantOrderController(AssistantOrderService service) {
    this.service = service;
  }

  /** get_my_orders: đơn mới nhất trước (limit 1–10, mặc định 5). */
  @GetMapping
  public Map<String, Object> myOrders(
      @RequestParam UUID userId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false, defaultValue = "5") int limit) {
    return service.myOrders(userId, status, Math.min(Math.max(limit, 1), 10));
  }

  /** get_order_by_code: tóm tắt đơn (kèm id) của chính user, 404 nếu không có. */
  @GetMapping("/by-code")
  public Map<String, Object> orderByCode(@RequestParam UUID userId, @RequestParam String code) {
    Map<String, Object> o = service.orderByCode(userId, code);
    if (o == null) throw ApiException.notFound("Không tìm thấy đơn hàng");
    return o;
  }

  public record IdsBody(@NotNull @Size(max = 100) List<UUID> ids) {}

  /** Mã đơn theo id: [{id, orderCode}] (get_my_complaints hiện mã đơn của khiếu nại). */
  @PostMapping("/codes")
  @ResponseStatus(HttpStatus.OK)
  public List<Map<String, Object>> codes(@Valid @RequestBody IdsBody body) {
    return service.codes(body.ids().stream().filter(Objects::nonNull).distinct().toList());
  }
}
