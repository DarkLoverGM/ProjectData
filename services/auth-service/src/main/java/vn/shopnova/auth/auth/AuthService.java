package vn.shopnova.auth.auth;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.shopnova.common.auth.JwtTokenService;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.auth.auth.dto.AuthRequests;
import vn.shopnova.auth.config.PasswordHasher;
import vn.shopnova.auth.firebase.FirebaseIdentity;
import vn.shopnova.auth.firebase.FirebaseService;
import vn.shopnova.auth.user.User;
import vn.shopnova.auth.user.UserRepository;
import vn.shopnova.auth.user.UserService;
import vn.shopnova.auth.user.UserViews;

@Service
public class AuthService {

  private final UserRepository users;
  private final RefreshTokenRepository refreshTokens;
  private final UserService userService;
  private final JwtTokenService jwt;
  private final RefreshTokenCodec refreshCodec;
  private final PasswordHasher hasher;
  private final FirebaseService firebase;
  private final TransactionTemplate tx;
  private final OutboxEventPublisher events;

  public AuthService(
      UserRepository users,
      RefreshTokenRepository refreshTokens,
      UserService userService,
      JwtTokenService jwt,
      RefreshTokenCodec refreshCodec,
      PasswordHasher hasher,
      FirebaseService firebase,
      TransactionTemplate tx,
      OutboxEventPublisher events) {
    this.users = users;
    this.events = events;
    this.refreshTokens = refreshTokens;
    this.userService = userService;
    this.jwt = jwt;
    this.refreshCodec = refreshCodec;
    this.hasher = hasher;
    this.firebase = firebase;
    this.tx = tx;
  }

  public Map<String, Object> register(AuthRequests.Register dto, String userAgent) {
    String email = dto.email().toLowerCase();
    String username = dto.username().toLowerCase();
    if (userService.findByEmail(email).isPresent()) {
      throw ApiException.conflict("Email đã được sử dụng");
    }
    if (userService.findByUsername(username).isPresent()) {
      throw ApiException.conflict("Username đã được sử dụng");
    }
    String passwordHash = hasher.hash(dto.password());

    User user =
        tx.execute(
            s -> {
              // Tài khoản đầu tiên của hệ thống là admin
              String role = users.count() == 0 ? Roles.ADMIN : Roles.CUSTOMER;
              User u = new User();
              u.setEmail(email);
              u.setUsername(username);
              u.setDisplayName(dto.displayName());
              u.setPasswordHash(passwordHash);
              u.setProvider(User.PROVIDER_LOCAL);
              u.setRole(role);
              u = users.saveAndFlush(u);
              // Hồ sơ khách hàng 1-1 do customer-service tạo khi nhận sự kiện (cùng transaction → outbox)
              publishRegistered(u);
              return u;
            });
    return issueTokens(user, userAgent, false);
  }

  public Map<String, Object> login(AuthRequests.Login dto, String userAgent) {
    String identifier = dto.identifier().trim().toLowerCase();
    User user = users.findByIdentifier(identifier).stream().findFirst().orElse(null);
    if (user == null
        || user.getPasswordHash() == null
        || !hasher.matches(dto.password(), user.getPasswordHash())) {
      throw ApiException.unauthorized("Sai thông tin đăng nhập");
    }
    if (!user.isActive()) {
      throw ApiException.unauthorized("Tài khoản đã bị khóa");
    }
    return issueTokens(user, userAgent, false);
  }

  public Map<String, Object> loginWithFirebase(String idToken, String userAgent) {
    FirebaseIdentity decoded;
    try {
      decoded = firebase.verifyIdToken(idToken);
    } catch (ApiException e) {
      if (e.status() == HttpStatus.SERVICE_UNAVAILABLE) throw e;
      throw ApiException.unauthorized("Firebase ID token không hợp lệ");
    } catch (Exception e) {
      throw ApiException.unauthorized("Firebase ID token không hợp lệ");
    }

    User user =
        tx.execute(
            s -> {
              Optional<User> byUid = users.findByFirebaseUid(decoded.uid());
              if (byUid.isPresent()) return byUid.get();
              if (decoded.email() == null || decoded.email().isBlank()) {
                throw ApiException.badRequest("Tài khoản OAuth2 phải có email");
              }
              if (!decoded.emailVerified()) {
                throw ApiException.badRequest("Email của tài khoản OAuth2 chưa được xác minh");
              }
              Optional<User> byEmail = userService.findByEmail(decoded.email());
              String sp = decoded.signInProvider() == null ? "" : decoded.signInProvider();
              String provider =
                  sp.startsWith("google")
                      ? User.PROVIDER_GOOGLE
                      : sp.startsWith("facebook") ? User.PROVIDER_FACEBOOK : User.PROVIDER_OTHER;

              if (byEmail.isPresent()) {
                User u = byEmail.get();
                u.setFirebaseUid(decoded.uid());
                if (u.getAvatarUrl() == null) u.setAvatarUrl(decoded.picture());
                return users.saveAndFlush(u);
              }
              String local = decoded.email().split("@")[0];
              String name = decoded.name() != null ? decoded.name() : local;
              User u = new User();
              u.setEmail(decoded.email().toLowerCase());
              u.setUsername(userService.generateUniqueUsername(local));
              u.setDisplayName(name.length() > 100 ? name.substring(0, 100) : name);
              u.setAvatarUrl(decoded.picture());
              u.setFirebaseUid(decoded.uid());
              u.setProvider(provider);
              u.setPasswordHash(null);
              u = users.saveAndFlush(u);
              publishRegistered(u);
              return u;
            });
    return issueTokens(user, userAgent, false);
  }

  public Map<String, Object> refresh(String refreshToken, String userAgent) {
    RefreshTokenCodec.Payload payload =
        refreshCodec
            .verify(refreshToken)
            .orElseThrow(
                () -> ApiException.unauthorized("Refresh token không hợp lệ hoặc đã hết hạn"));

    RefreshToken stored = refreshTokens.findById(payload.jti()).orElse(null);
    if (stored == null || !stored.getTokenHash().equals(RefreshTokenCodec.sha256(refreshToken))) {
      throw ApiException.unauthorized("Refresh token không hợp lệ");
    }
    if (stored.getRevokedAt() != null) {
      // Token đã dùng lại → nghi bị đánh cắp: thu hồi toàn bộ phiên của user
      revokeAll(stored.getUserId());
      throw ApiException.unauthorized("Refresh token đã bị thu hồi");
    }
    if (stored.getExpiresAt().isBefore(Instant.now())) {
      throw ApiException.unauthorized("Refresh token đã hết hạn");
    }

    refreshTokens.revoke(stored.getId(), Instant.now());
    User user = userService.findById(stored.getUserId());
    return issueTokens(user, userAgent, true);
  }

  public Map<String, Object> logout(String refreshToken) {
    refreshTokens.revokeByHash(RefreshTokenCodec.sha256(refreshToken), Instant.now());
    return Map.of("success", true);
  }

  public Map<String, Object> revokeAll(UUID userId) {
    refreshTokens.revokeAllForUser(userId, Instant.now());
    return Map.of("success", true);
  }

  public Map<String, Object> changePassword(UUID userId, AuthRequests.ChangePassword dto) {
    User user = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Unauthorized"));
    if (user.getPasswordHash() != null
        && !hasher.matches(dto.currentPassword(), user.getPasswordHash())) {
      throw ApiException.badRequest("Mật khẩu hiện tại không đúng");
    }
    String hash = hasher.hash(dto.newPassword());
    tx.executeWithoutResult(
        s -> {
          User u = users.findById(userId).orElseThrow();
          u.setPasswordHash(hash);
          users.save(u);
        });
    revokeAll(userId);
    return Map.of("success", true);
  }

  /**
   * @param withCustomer refresh dùng findById (load relation customer) nên user trả về có key
   *     {@code customer}; register/login/firebase thì không — giống NestJS.
   */
  private Map<String, Object> issueTokens(User user, String userAgent, boolean withCustomer) {
    String accessToken =
        jwt.signAccessToken(user.getId().toString(), user.getUsername(), user.getRole());
    RefreshTokenCodec.Issued issued = refreshCodec.sign(user.getId());
    String ua = userAgent == null ? null : userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent;
    refreshTokens.save(
        new RefreshToken(
            issued.jti(), user.getId(), RefreshTokenCodec.sha256(issued.token()), issued.expiresAt(), ua));

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("accessToken", accessToken);
    res.put("refreshToken", issued.token());
    res.put("tokenType", "Bearer");
    res.put(
        "user",
        withCustomer ? userService.publicWithCustomer(user) : UserViews.publicUser(user, false, null));
    return res;
  }

  /** Sự kiện {@code user.registered} {userId, email, displayName} — gọi TRONG transaction tạo user. */
  private void publishRegistered(User u) {
    events.publish("user.registered", registeredPayload(u));
  }

  static Map<String, Object> registeredPayload(User u) {
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("userId", u.getId().toString());
    p.put("email", u.getEmail());
    p.put("displayName", u.getDisplayName());
    return p;
  }
}
