package vn.shopnova.auth.internal;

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
import vn.shopnova.auth.user.UserRepository;
import vn.shopnova.auth.user.UserViews;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;

/** API nội bộ của auth-service (docs/CONTRACTS.md §3), bảo vệ bằng X-Internal-Token. Trả {@code UserDto}. */
@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

  public record IdsRequest(List<String> ids) {}

  private final UserRepository users;

  public InternalUserController(UserRepository users) {
    this.users = users;
  }

  /** Admin tạo sớm nhất (chat-service: hội thoại "hỗ trợ từ Sàn"). */
  @GetMapping("/first-admin")
  public Map<String, Object> firstAdmin() {
    return users
        .findFirstByRoleOrderByCreatedAtAsc(Roles.ADMIN)
        .map(UserViews::entity)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy admin"));
  }

  @GetMapping("/{id}")
  public Map<String, Object> user(@PathVariable UUID id) {
    return users
        .findById(id)
        .map(UserViews::entity)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy người dùng"));
  }

  /** Id không tồn tại (hoặc sai định dạng) bị bỏ qua. */
  @PostMapping("/batch")
  public List<Map<String, Object>> batch(@RequestBody(required = false) IdsRequest req) {
    List<UUID> ids = parse(req);
    if (ids.isEmpty()) return List.of();
    return users.findByIdIn(ids).stream().map(UserViews::entity).toList();
  }

  static List<UUID> parse(IdsRequest req) {
    List<UUID> out = new ArrayList<>();
    if (req == null || req.ids() == null) return out;
    for (String s : req.ids()) {
      try {
        if (s != null) out.add(UUID.fromString(s));
      } catch (IllegalArgumentException ignored) {
        // bỏ qua id sai định dạng
      }
    }
    return out.stream().distinct().toList();
  }
}
