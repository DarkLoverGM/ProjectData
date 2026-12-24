package vn.shopnova.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Refresh token: JWT_REFRESH_SECRET, JWT_REFRESH_TTL_DAYS (mặc định 30 ngày). */
@ConfigurationProperties(prefix = "shopnova.auth")
public record AuthProperties(String refreshSecret, Integer refreshTtlDays) {
  public AuthProperties {
    if (refreshSecret == null || refreshSecret.isBlank()) {
      refreshSecret = "change-me-refresh-secret-at-least-32-bytes";
    }
    if (refreshTtlDays == null || refreshTtlDays <= 0) refreshTtlDays = 30;
  }
}
