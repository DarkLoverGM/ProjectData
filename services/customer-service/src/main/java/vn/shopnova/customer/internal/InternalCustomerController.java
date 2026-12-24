package vn.shopnova.customer.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.customer.customer.CustomerRepository;
import vn.shopnova.customer.customer.CustomerService;
import vn.shopnova.customer.customer.CustomerViews;

/** API nội bộ của customer-service (docs/CONTRACTS.md §3), bảo vệ bằng X-Internal-Token. */
@RestController
@RequestMapping("/internal/customers")
public class InternalCustomerController {

  public record IdsRequest(List<String> ids) {}

  public record UserIdsRequest(List<String> userIds) {}

  private final CustomerRepository customers;
  private final CustomerService customerService;

  public InternalCustomerController(CustomerRepository customers, CustomerService customerService) {
    this.customers = customers;
    this.customerService = customerService;
  }

  /** Tự tạo hồ sơ nếu chưa có (như getOrCreateForUser); 404 nếu user không tồn tại bên auth-service. */
  @GetMapping("/by-user/{userId}")
  public Map<String, Object> byUser(@PathVariable UUID userId) {
    return CustomerViews.full(customerService.getOrCreateForUser(userId));
  }

  /** Id không tồn tại / sai định dạng bị bỏ qua. */
  @PostMapping("/batch")
  public List<Map<String, Object>> batch(@RequestBody(required = false) IdsRequest req) {
    List<UUID> ids = parse(req == null ? null : req.ids());
    if (ids.isEmpty()) return List.of();
    return customers.findByIdIn(ids).stream().map(CustomerViews::full).toList();
  }

  /** Hồ sơ của nhiều user (không tự tạo) — auth-service lồng vào {@code user.customer}. */
  @PostMapping("/by-users")
  public List<Map<String, Object>> byUsers(@RequestBody(required = false) UserIdsRequest req) {
    List<UUID> ids = parse(req == null ? null : req.userIds());
    if (ids.isEmpty()) return List.of();
    return customers.findByUserIdIn(ids).stream().map(CustomerViews::full).toList();
  }

  @GetMapping("/count")
  public Map<String, Object> count() {
    return Map.of("count", customers.count());
  }

  static List<UUID> parse(List<String> raw) {
    List<UUID> out = new ArrayList<>();
    if (raw == null) return out;
    for (String s : raw) {
      try {
        if (s != null) out.add(UUID.fromString(s));
      } catch (IllegalArgumentException ignored) {
        // bỏ qua id sai định dạng
      }
    }
    return out.stream().distinct().toList();
  }
}
