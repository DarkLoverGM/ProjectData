package vn.shopnova.common.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import vn.shopnova.common.error.ApiException;

/**
 * Tương đương JwtAuthGuard + RolesGuard của NestJS:
 * mọi route mặc định cần đăng nhập, trừ khi có {@link Public}; {@link Roles} giới hạn vai trò.
 * Route /internal/** do {@code InternalApiInterceptor} bảo vệ nên bỏ qua ở đây.
 */
public class AuthInterceptor implements HandlerInterceptor {

  public static final String USER_ATTR = AuthInterceptor.class.getName() + ".user";

  private final JwtTokenService jwt;

  public AuthInterceptor(JwtTokenService jwt) {
    this.jwt = jwt;
  }

  @Override
  public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
    if (!(handler instanceof HandlerMethod hm)) return true;
    if (req.getRequestURI().startsWith("/internal/")) return true;

    boolean isPublic =
        AnnotatedElementUtils.hasAnnotation(hm.getMethod(), Public.class)
            || AnnotatedElementUtils.hasAnnotation(hm.getBeanType(), Public.class);

    String token = JwtTokenService.extractBearer(req.getHeader("Authorization"));
    if (token == null) {
      if (!isPublic) throw ApiException.unauthorized("Thiếu access token");
    } else {
      Optional<AuthUser> user = jwt.verify(token);
      if (user.isPresent()) {
        req.setAttribute(USER_ATTR, user.get());
      } else if (!isPublic) {
        throw ApiException.unauthorized("Access token không hợp lệ hoặc đã hết hạn");
      }
    }

    Roles roles = AnnotatedElementUtils.findMergedAnnotation(hm.getMethod(), Roles.class);
    if (roles == null) roles = AnnotatedElementUtils.findMergedAnnotation(hm.getBeanType(), Roles.class);
    if (roles != null && roles.value().length > 0) {
      AuthUser user = (AuthUser) req.getAttribute(USER_ATTR);
      if (user == null || Arrays.stream(roles.value()).noneMatch(r -> r.equals(user.role()))) {
        throw ApiException.forbidden("Bạn không có quyền thực hiện thao tác này");
      }
    }
    return true;
  }

  public static AuthUser currentUser(HttpServletRequest req) {
    return (AuthUser) req.getAttribute(USER_ATTR);
  }
}
