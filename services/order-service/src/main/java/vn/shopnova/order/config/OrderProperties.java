package vn.shopnova.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình order-service (giống biến môi trường bản NestJS).
 *
 * @param powDifficulty POW_DIFFICULTY — số chữ số 0 đầu hash SHA-256 (mặc định 4)
 * @param powMinDelayMs POW_MIN_DELAY_MS — thời gian tối thiểu từ lúc cấp challenge tới lúc submit
 * @param autoConfirmIdleMinutes AUTO_CONFIRM_IDLE_MINUTES — đơn pending không hoạt động quá lâu thì tự xác nhận
 * @param paymentWebhookSecret PAYMENT_WEBHOOK_SECRET — rỗng = không kiểm tra header x-webhook-secret
 */
@ConfigurationProperties(prefix = "shopnova.order")
public record OrderProperties(
    Integer powDifficulty,
    Long powMinDelayMs,
    Long autoConfirmIdleMinutes,
    String paymentWebhookSecret) {

  public OrderProperties {
    if (powDifficulty == null) powDifficulty = 4;
    if (powMinDelayMs == null) powMinDelayMs = 800L;
    if (autoConfirmIdleMinutes == null) autoConfirmIdleMinutes = 120L;
    if (paymentWebhookSecret != null && paymentWebhookSecret.isBlank()) paymentWebhookSecret = null;
  }
}
