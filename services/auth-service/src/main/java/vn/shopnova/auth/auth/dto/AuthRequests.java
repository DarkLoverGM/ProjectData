package vn.shopnova.auth.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.shopnova.auth.user.dto.Validators;

/** DTO của /api/auth/** (tương đương auth.dto.ts). */
public final class AuthRequests {
  private AuthRequests() {}

  public record Register(
      @NotNull(message = "must be an email")
          @Pattern(regexp = Validators.EMAIL, message = "must be an email")
          @Size(max = 255, message = "must be shorter than or equal to 255 characters")
          String email,
      @NotNull(message = "chỉ gồm chữ, số, dấu _ hoặc . (3-30 ký tự)")
          @Pattern(regexp = "^[a-zA-Z0-9_.]{3,30}$", message = "chỉ gồm chữ, số, dấu _ hoặc . (3-30 ký tự)")
          String username,
      @NotNull(message = "must be a string")
          @Size(min = 1, max = 100, message = "must be longer than or equal to 1 and shorter than or equal to 100 characters")
          String displayName,
      @NotNull(message = "must be a string")
          @Size(min = 6, max = 72, message = "must be longer than or equal to 6 and shorter than or equal to 72 characters")
          String password) {}

  /** identifier = email hoặc username */
  public record Login(
      @NotBlank(message = "should not be empty") String identifier,
      @NotBlank(message = "should not be empty") String password) {}

  /** Firebase ID token — client lấy bằng {@code await user.getIdToken()} sau khi đăng nhập OAuth2. */
  public record FirebaseLogin(@NotBlank(message = "should not be empty") String idToken) {}

  public record RefreshTokenRequest(@NotBlank(message = "should not be empty") String refreshToken) {}

  public record ChangePassword(
      @NotBlank(message = "should not be empty") String currentPassword,
      @NotNull(message = "must be a string")
          @Size(min = 6, max = 72, message = "must be longer than or equal to 6 and shorter than or equal to 72 characters")
          String newPassword) {}
}
