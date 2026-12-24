package vn.shopnova.common.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình JWT dùng chung (chỉ identity-service ký token, các service khác chỉ verify). */
@ConfigurationProperties(prefix = "shopnova.jwt")
public record JwtProperties(String accessSecret, String accessTtl) {

  public JwtProperties {
    if (accessSecret == null || accessSecret.isBlank()) {
      accessSecret = "change-me-access-secret-at-least-32-bytes";
    }
    if (accessTtl == null || accessTtl.isBlank()) accessTtl = "15m";
  }
}
