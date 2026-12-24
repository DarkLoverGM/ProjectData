package vn.shopnova.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** FIREBASE_SERVICE_ACCOUNT_PATH hoặc FIREBASE_PROJECT_ID / CLIENT_EMAIL / PRIVATE_KEY. */
@ConfigurationProperties(prefix = "shopnova.firebase")
public record FirebaseProperties(
    String serviceAccountPath, String projectId, String clientEmail, String privateKey) {

  static boolean has(String v) {
    return v != null && !v.isBlank();
  }

  public boolean hasPath() {
    return has(serviceAccountPath);
  }

  public boolean hasInlineCredentials() {
    return has(projectId) && has(clientEmail) && has(privateKey);
  }
}
