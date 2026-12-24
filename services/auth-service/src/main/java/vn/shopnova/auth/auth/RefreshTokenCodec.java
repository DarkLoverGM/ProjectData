package vn.shopnova.auth.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;
import vn.shopnova.auth.config.AuthProperties;

/**
 * Ký / kiểm tra refresh token: JWT HS256 {@code { sub, jti, iat, exp }} bằng JWT_REFRESH_SECRET,
 * hạn JWT_REFRESH_TTL_DAYS ngày — giống {@code jwtService.signAsync({sub, jti}, {secret, expiresIn})}.
 */
@Component
public class RefreshTokenCodec {

  public record Payload(UUID userId, UUID jti) {}

  public record Issued(String token, UUID jti, Instant expiresAt) {}

  private final SecretKey key;
  private final Duration ttl;

  public RefreshTokenCodec(AuthProperties props) {
    this.key = Keys.hmacShaKeyFor(padSecret(props.refreshSecret()));
    this.ttl = Duration.ofDays(props.refreshTtlDays());
  }

  /** Như JwtTokenService: secret &lt; 32 byte (môi trường dev) được lặp lại cho đủ khóa HS256. */
  private static byte[] padSecret(String secret) {
    byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
    if (raw.length >= 32) return raw;
    byte[] out = new byte[32];
    for (int i = 0; i < out.length; i++) out[i] = raw[i % raw.length];
    return out;
  }

  public Duration ttl() {
    return ttl;
  }

  public Issued sign(UUID userId) {
    UUID jti = UUID.randomUUID();
    Instant now = Instant.now();
    Instant exp = now.plus(ttl);
    String token =
        Jwts.builder()
            .subject(userId.toString())
            .id(jti.toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(exp))
            .signWith(key, Jwts.SIG.HS256)
            .compact();
    return new Issued(token, jti, exp);
  }

  public Optional<Payload> verify(String token) {
    if (token == null || token.isBlank()) return Optional.empty();
    try {
      Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
      if (c.getSubject() == null || c.getId() == null) return Optional.empty();
      return Optional.of(new Payload(UUID.fromString(c.getSubject()), UUID.fromString(c.getId())));
    } catch (JwtException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  public static String sha256(String value) {
    try {
      byte[] d = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(d);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
