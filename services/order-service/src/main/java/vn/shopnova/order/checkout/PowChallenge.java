package vn.shopnova.order.checkout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import vn.shopnova.common.error.ApiException;

/** Bản ghi challenge Proof-of-Work (lưu trong Redis) + logic kiểm tra lời giải (thuần, dễ test). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PowChallenge(
    String challengeId,
    String userId,
    String salt,
    int difficulty,
    long issuedAt,
    long expiresAt,
    long minHumanDelayMs) {

  /** sha256(`${salt}:${nonce}`) dạng hex. */
  public static String hash(String salt, String nonce) {
    try {
      byte[] d = MessageDigest.getInstance("SHA-256")
          .digest((salt + ":" + nonce).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(d);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /**
   * Kiểm tra lời giải của challenge đã lấy ra (và đã xóa — single-use). Ném 400 với đúng thông
   * báo của bản NestJS nếu sai.
   */
  public void verify(String requestUserId, String nonce, long now) {
    if (!userId.equals(requestUserId)) {
      throw ApiException.badRequest("Phiên xác thực PoW không hợp lệ");
    }
    if (now > expiresAt) {
      throw ApiException.badRequest("Phiên xác thực PoW đã hết hạn, vui lòng thử lại");
    }
    if (now - issuedAt < minHumanDelayMs) {
      throw ApiException.badRequest("Thao tác nhanh bất thường (nghi ngờ bot). Vui lòng thử lại.");
    }
    if (!hash(salt, nonce).startsWith("0".repeat(difficulty))) {
      throw ApiException.badRequest("Lời giải Proof-of-Work không hợp lệ");
    }
  }
}
