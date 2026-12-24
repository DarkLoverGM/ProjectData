package vn.shopnova.common.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.web.servlet.HandlerInterceptor;
import vn.shopnova.common.error.ApiException;

/**
 * Bảo vệ API nội bộ {@code /internal/**}: chỉ service khác (có header X-Internal-Token đúng)
 * mới gọi được. Gateway không route /internal ra ngoài, đây là lớp bảo vệ thứ hai.
 */
public class InternalApiInterceptor implements HandlerInterceptor {

  public static final String HEADER = "X-Internal-Token";

  private final byte[] expected;

  public InternalApiInterceptor(String secret) {
    this.expected = secret.getBytes(StandardCharsets.UTF_8);
  }

  @Override
  public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
    String token = req.getHeader(HEADER);
    if (token == null
        || !MessageDigest.isEqual(expected, token.getBytes(StandardCharsets.UTF_8))) {
      throw ApiException.forbidden("Internal API");
    }
    return true;
  }
}
