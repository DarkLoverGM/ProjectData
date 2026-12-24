package vn.shopnova.common.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param newGroupOffset vị trí bắt đầu đọc khi consumer group của service CHƯA tồn tại: {@code 0} (mặc định)
 *     = đọc lại toàn bộ stream; {@code $} = chỉ nhận sự kiện mới (vd notification-service không tạo thông báo
 *     cho đơn hàng cũ). Group đã tồn tại thì luôn đọc tiếp từ chỗ đã dừng.
 */
@ConfigurationProperties(prefix = "shopnova.messaging")
public record MessagingProperties(
    String stream,
    String realtimeChannel,
    Long relayIntervalMs,
    Boolean consumerEnabled,
    String newGroupOffset) {
  public MessagingProperties {
    if (stream == null || stream.isBlank()) stream = "shopnova:events";
    if (realtimeChannel == null || realtimeChannel.isBlank()) realtimeChannel = "shopnova:realtime";
    if (relayIntervalMs == null) relayIntervalMs = 500L;
    if (consumerEnabled == null) consumerEnabled = true;
    if (newGroupOffset == null || newGroupOffset.isBlank()) newGroupOffset = "0";
  }

  /** Stream chứa sự kiện không xử lý được (hết lượt thử lại hoặc dữ liệu sai). */
  public String deadStream() {
    return stream + ":dead";
  }
}
