package vn.shopnova.auth.user;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.auth.user.dto.AdminUpdateUserRequest;
import vn.shopnova.auth.user.dto.UpdateProfileRequest;

@RestController
@RequestMapping("/api/users")
public class UserController {

  private final UserService users;

  public UserController(UserService users) {
    this.users = users;
  }

  @GetMapping("/me")
  public Map<String, Object> me(@CurrentUser AuthUser user) {
    return users.getMe(UUID.fromString(user.id()));
  }

  @PatchMapping("/me")
  public Map<String, Object> updateMe(
      @CurrentUser AuthUser user, @Valid @RequestBody UpdateProfileRequest dto) {
    return users.updateProfile(UUID.fromString(user.id()), dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping
  public Paginated<Map<String, Object>> list(
      @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer limit) {
    return users.listAll(PageQuery.of(page, limit));
  }

  @Roles(Roles.ADMIN)
  @PatchMapping("/{id}")
  public Map<String, Object> adminUpdate(
      @PathVariable UUID id, @Valid @RequestBody AdminUpdateUserRequest dto) {
    return users.adminUpdate(id, dto);
  }
}
