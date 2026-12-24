package vn.shopnova.common.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import vn.shopnova.common.auth.AuthInterceptor;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.error.ApiException;

/**
 * Rate limit trong bộ nhớ của từng instance (giống RateLimitGuard bên NestJS).
 * Phải đăng ký SAU {@link AuthInterceptor} để lấy được userId.
 */
public class RateLimitInterceptor implements HandlerInterceptor {

  private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

  @Override
  public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
    if (!(handler instanceof HandlerMethod hm)) return true;
    RateLimit opt = hm.getMethodAnnotation(RateLimit.class);
    if (opt == null) return true;

    AuthUser user = AuthInterceptor.currentUser(req);
    String actor = user != null ? user.id() : ClientIp.resolve(req);
    Object pattern = req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
    String key = actor + ":" + req.getMethod() + ":" + (pattern != null ? pattern : req.getRequestURI());

    long now = System.currentTimeMillis();
    long cutoff = now - opt.windowMs();
    Deque<Long> q = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
    synchronized (q) {
      while (!q.isEmpty() && q.peekFirst() <= cutoff) q.pollFirst();
      if (q.size() >= opt.limit()) {
        long retry = Math.max(1, (long) Math.ceil((q.peekFirst() + opt.windowMs() - now) / 1000.0));
        throw ApiException.tooManyRequests(
                "Bạn thao tác quá nhanh. Vui lòng thử lại sau " + retry + " giây.")
            .withHeader("Retry-After", String.valueOf(retry));
      }
      q.addLast(now);
    }
    if (buckets.size() > 5000) {
      buckets.entrySet().removeIf(e -> {
        synchronized (e.getValue()) {
          return e.getValue().isEmpty() || e.getValue().peekLast() <= cutoff;
        }
      });
    }
    return true;
  }
}
