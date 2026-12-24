package vn.shopnova.auth.config;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Component;

/**
 * BCrypt cost 10, tiền tố $2b$ như bcryptjs. Mật khẩu được cắt ở 72 byte UTF-8 giống bcryptjs
 * (Spring Security từ chối mật khẩu &gt; 72 byte, còn bcryptjs cắt im lặng) nên hash 2 bên dùng lẫn được.
 */
@Component
public class PasswordHasher {

  private static final int MAX_BYTES = 72;

  public String hash(String raw) {
    return BCrypt.hashpw(bytes(raw), BCrypt.gensalt("$2b", 10));
  }

  public boolean matches(String raw, String hash) {
    if (raw == null || hash == null || hash.isBlank()) return false;
    try {
      return BCrypt.checkpw(bytes(raw), hash);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static byte[] bytes(String raw) {
    byte[] b = raw.getBytes(StandardCharsets.UTF_8);
    return b.length > MAX_BYTES ? Arrays.copyOf(b, MAX_BYTES) : b;
  }
}
