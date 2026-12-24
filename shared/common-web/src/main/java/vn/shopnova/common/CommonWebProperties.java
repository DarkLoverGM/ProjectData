package vn.shopnova.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "shopnova")
public record CommonWebProperties(String internalSecret) {
  public CommonWebProperties {
    if (internalSecret == null || internalSecret.isBlank()) {
      internalSecret = "change-me-internal-secret";
    }
  }
}
