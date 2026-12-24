package vn.shopnova.order.checkout;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.order.config.OrderProperties;
import vn.shopnova.order.order.OrderDtos.PowSolutionDto;

/**
 * Proof-of-Work chống bot trước khi đặt hàng. Challenge lưu trên Redis (TTL 2 phút) thay vì bộ nhớ
 * để chạy được nhiều instance; lấy ra bằng GETDEL nên mỗi challenge chỉ dùng được 1 lần.
 */
@Service
public class CheckoutPowService {

  static final String KEY_PREFIX = "checkout:pow:";
  static final long TTL_MS = 120_000;
  static final String UNAVAILABLE = "Hàng đợi đặt hàng đang không khả dụng, vui lòng thử lại sau.";

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;
  private final OrderProperties props;
  private final SecureRandom random = new SecureRandom();

  public CheckoutPowService(StringRedisTemplate redis, ObjectMapper mapper, OrderProperties props) {
    this.redis = redis;
    this.mapper = mapper;
    this.props = props;
  }

  public Map<String, Object> issueChallenge(String userId) {
    long now = System.currentTimeMillis();
    byte[] salt = new byte[16];
    random.nextBytes(salt);
    PowChallenge c = new PowChallenge(
        UUID.randomUUID().toString(), userId, HexFormat.of().formatHex(salt),
        props.powDifficulty(), now, now + TTL_MS, props.powMinDelayMs());
    try {
      redis.opsForValue().set(KEY_PREFIX + c.challengeId(), mapper.writeValueAsString(c), Duration.ofMillis(TTL_MS));
    } catch (RuntimeException e) {
      throw ApiException.serviceUnavailable(UNAVAILABLE);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("challengeId", c.challengeId());
    out.put("salt", c.salt());
    out.put("difficulty", c.difficulty());
    out.put("minHumanDelayMs", c.minHumanDelayMs());
    out.put("expiresAt", c.expiresAt());
    return out;
  }

  public void verifyAndConsume(String userId, PowSolutionDto payload) {
    if (payload == null || payload.challengeId() == null || payload.nonce() == null) {
      throw ApiException.badRequest("Thiếu mã xác thực chống bot (Proof-of-Work)");
    }
    String json;
    try {
      // Single-use: lấy và xóa nguyên tử để chống replay (kể cả giữa nhiều instance)
      json = redis.opsForValue().getAndDelete(KEY_PREFIX + payload.challengeId());
    } catch (RuntimeException e) {
      throw ApiException.serviceUnavailable(UNAVAILABLE);
    }
    if (json == null) {
      throw ApiException.badRequest("Phiên xác thực PoW không tồn tại hoặc đã được sử dụng");
    }
    PowChallenge record = mapper.readValue(json, PowChallenge.class);
    record.verify(userId, payload.nonce(), System.currentTimeMillis());
  }
}
