package vn.shopnova.media.upload;

import java.nio.charset.StandardCharsets;

/**
 * Nhận diện định dạng ảnh từ các byte đầu tệp (magic bytes) — bản Java của image-signature.ts.
 * Không tin {@code Content-Type} và tên tệp do trình duyệt gửi: người dùng có thể đổi đuôi
 * một tệp HTML/SVG thành .png. Chỉ nội dung tệp quyết định đây có phải ảnh hay không.
 */
public enum ImageKind {
  JPEG(".jpg", "image/jpeg"),
  PNG(".png", "image/png"),
  GIF(".gif", "image/gif"),
  WEBP(".webp", "image/webp");

  /** Số byte đầu cần đọc để nhận diện. */
  public static final int HEADER_BYTES = 12;

  private static final byte[] JPEG_SIG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
  private static final byte[] PNG_SIG = {
    (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
  };
  private static final byte[] GIF87 = latin1("GIF87a");
  private static final byte[] GIF89 = latin1("GIF89a");
  private static final byte[] RIFF = latin1("RIFF");
  private static final byte[] WEBP_SIG = latin1("WEBP");

  private final String ext;
  private final String mime;

  ImageKind(String ext, String mime) {
    this.ext = ext;
    this.mime = mime;
  }

  public String ext() {
    return ext;
  }

  public String mime() {
    return mime;
  }

  /** Tên ngắn như bản NestJS: jpeg | png | gif | webp. */
  public String id() {
    return name().toLowerCase();
  }

  /** Trả loại ảnh, hoặc null nếu không phải JPEG/PNG/GIF/WEBP. */
  public static ImageKind detect(byte[] buf) {
    if (buf == null) return null;
    return detect(buf, buf.length);
  }

  /** Như {@link #detect(byte[])} nhưng chỉ xét {@code len} byte đầu của {@code buf}. */
  public static ImageKind detect(byte[] buf, int len) {
    if (buf == null) return null;
    len = Math.min(len, buf.length);
    if (startsWith(buf, len, JPEG_SIG, 0)) return JPEG;
    if (startsWith(buf, len, PNG_SIG, 0)) return PNG;
    if (startsWith(buf, len, GIF87, 0) || startsWith(buf, len, GIF89, 0)) return GIF;
    // RIFF....WEBP
    if (startsWith(buf, len, RIFF, 0) && startsWith(buf, len, WEBP_SIG, 8)) return WEBP;
    return null;
  }

  private static boolean startsWith(byte[] buf, int len, byte[] sig, int offset) {
    if (len < offset + sig.length) return false;
    for (int i = 0; i < sig.length; i++) {
      if (buf[offset + i] != sig[i]) return false;
    }
    return true;
  }

  private static byte[] latin1(String s) {
    return s.getBytes(StandardCharsets.ISO_8859_1);
  }
}
