package vn.shopnova.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Header bảo vệ giống backend/src/common/security-headers.ts: service chỉ trả JSON / ảnh / SSE
 * nên CSP được khóa chặt (trừ Swagger UI ở /docs và /v3/api-docs).
 */
public class SecurityHeadersFilter extends OncePerRequestFilter {

  private static final String STRICT_CSP =
      String.join(
          "; ",
          "default-src 'none'",
          "img-src 'self'",
          "style-src 'unsafe-inline'",
          "frame-ancestors 'none'",
          "base-uri 'none'",
          "form-action 'none'",
          "sandbox");

  @Override
  protected void doFilterInternal(
      HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
    res.setHeader("X-Frame-Options", "DENY");
    String path = req.getRequestURI();
    if (!path.startsWith("/docs") && !path.startsWith("/swagger-ui") && !path.startsWith("/v3/api-docs")) {
      res.setHeader("Content-Security-Policy", STRICT_CSP);
    }
    chain.doFilter(req, res);
  }
}
