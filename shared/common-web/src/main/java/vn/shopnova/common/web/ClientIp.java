package vn.shopnova.common.web;

import jakarta.servlet.http.HttpServletRequest;

/** IP thật của client khi đi qua Nginx / API Gateway (X-Forwarded-For). */
public final class ClientIp {
  private ClientIp() {}

  public static String resolve(HttpServletRequest req) {
    String xff = req.getHeader("X-Forwarded-For");
    if (xff != null && !xff.isBlank()) return xff.split(",")[0].trim();
    String real = req.getHeader("X-Real-IP");
    if (real != null && !real.isBlank()) return real.trim();
    return req.getRemoteAddr();
  }
}
