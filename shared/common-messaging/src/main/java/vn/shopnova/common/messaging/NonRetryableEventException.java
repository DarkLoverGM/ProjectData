package vn.shopnova.common.messaging;

/**
 * Handler ném lỗi này khi sự kiện sai dữ liệu, thử lại cũng vô ích: {@link StreamEventConsumer} chuyển
 * ngay sự kiện sang stream {@code <stream>:dead} (kèm lý do) và ACK, không chờ hết
 * {@code MAX_ATTEMPTS} lượt như lỗi tạm thời.
 */
public class NonRetryableEventException extends RuntimeException {

  public NonRetryableEventException(String message) {
    super(message);
  }

  public NonRetryableEventException(String message, Throwable cause) {
    super(message, cause);
  }
}
