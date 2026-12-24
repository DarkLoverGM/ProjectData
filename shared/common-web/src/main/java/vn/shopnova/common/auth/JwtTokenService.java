package vn.shopnova.common.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;

/**
 * Ký / kiểm tra access token HS256 với payload {@code { sub, username, role }}
 * — cùng định dạng với @nestjs/jwt nên token của 2 bản backend dùng lẫn được.
 */
public class JwtTokenService {

  private final SecretKey key;
  private final Duration accessTtl;

  public JwtTokenService(JwtProperties props) {
    this.key = Keys.hmacShaKeyFor(padSecret(props.accessSecret()));
    this.accessTtl = DurationParser.parse(props.accessTtl(), Duration.ofMinutes(15));
  }

  /** jjwt yêu cầu khóa HS256 ≥ 32 byte; secret ngắn hơn (môi trường dev) được lặp lại cho đủ. */
  private static byte[] padSecret(String secret) {
    byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
    if (raw.length >= 32) return raw;
    byte[] out = new byte[32];
    for (int i = 0; i < out.length; i++) out[i] = raw[i % raw.length];
    return out;
  }

  public Duration accessTtl() {
    return accessTtl;
  }

  public String signAccessToken(String userId, String username, String role) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(userId)
        .claim("username", username)
        .claim("role", role)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(accessTtl)))
        .signWith(key, Jwts.SIG.HS256)
        .compact();
  }

  public Optional<AuthUser> verify(String token) {
    if (token == null || token.isBlank()) return Optional.empty();
    try {
      Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
      String role = claims.get("role", String.class);
      return Optional.of(
          new AuthUser(
              claims.getSubject(),
              claims.get("username", String.class),
              role == null ? Roles.CUSTOMER : role));
    } catch (JwtException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /** Lấy token từ header {@code Authorization: Bearer <token>}. */
  public static String extractBearer(String header) {
    if (header == null) return null;
    String[] parts = header.trim().split("\\s+", 2);
    if (parts.length == 2 && parts[0].equalsIgnoreCase("bearer") && !parts[1].isBlank()) {
      return parts[1];
    }
    return null;
  }
}
