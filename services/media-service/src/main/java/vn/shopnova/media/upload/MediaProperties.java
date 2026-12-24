package vn.shopnova.media.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param uploadDir thư mục lưu ảnh (env UPLOAD_DIR, mặc định ./uploads)
 * @param publicBaseUrl gốc URL trả cho client (env PUBLIC_BASE_URL); rỗng thì suy từ request
 *     (đã tính X-Forwarded-* do gateway gắn)
 */
@ConfigurationProperties(prefix = "shopnova.media")
public record MediaProperties(String uploadDir, String publicBaseUrl) {
  public MediaProperties {
    if (uploadDir == null || uploadDir.isBlank()) uploadDir = "./uploads";
    if (publicBaseUrl != null) {
      publicBaseUrl = publicBaseUrl.trim().replaceAll("/+$", "");
      if (publicBaseUrl.isEmpty()) publicBaseUrl = null;
    }
  }
}
