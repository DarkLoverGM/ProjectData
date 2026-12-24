package vn.shopnova.auth.auth;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.web.RateLimit;
import vn.shopnova.auth.auth.dto.AuthRequests;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService auth;

  public AuthController(AuthService auth) {
    this.auth = auth;
  }

  @Public
  @RateLimit(limit = 10, windowMs = 60_000)
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> register(
      @Valid @RequestBody AuthRequests.Register dto,
      @RequestHeader(value = "User-Agent", required = false) String ua) {
    return auth.register(dto, ua);
  }

  @Public
  @RateLimit(limit = 10, windowMs = 60_000)
  @PostMapping("/login")
  public Map<String, Object> login(
      @Valid @RequestBody AuthRequests.Login dto,
      @RequestHeader(value = "User-Agent", required = false) String ua) {
    return auth.login(dto, ua);
  }

  /** Đăng nhập OAuth2 (Google/Facebook...) qua Firebase Authentication */
  @Public
  @PostMapping("/firebase")
  public Map<String, Object> firebase(
      @Valid @RequestBody AuthRequests.FirebaseLogin dto,
      @RequestHeader(value = "User-Agent", required = false) String ua) {
    return auth.loginWithFirebase(dto.idToken(), ua);
  }

  @Public
  @PostMapping("/refresh")
  public Map<String, Object> refresh(
      @Valid @RequestBody AuthRequests.RefreshTokenRequest dto,
      @RequestHeader(value = "User-Agent", required = false) String ua) {
    return auth.refresh(dto.refreshToken(), ua);
  }

  @Public
  @PostMapping("/logout")
  public Map<String, Object> logout(@Valid @RequestBody AuthRequests.RefreshTokenRequest dto) {
    return auth.logout(dto.refreshToken());
  }

  /** Đăng xuất khỏi mọi thiết bị */
  @PostMapping("/logout-all")
  public Map<String, Object> logoutAll(@CurrentUser AuthUser user) {
    return auth.revokeAll(UUID.fromString(user.id()));
  }

  @PatchMapping("/password")
  public Map<String, Object> changePassword(
      @CurrentUser AuthUser user, @Valid @RequestBody AuthRequests.ChangePassword dto) {
    return auth.changePassword(UUID.fromString(user.id()), dto);
  }
}
