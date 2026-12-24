package vn.shopnova.order.messaging;

/**
 * Lab 04 phần B/C trên Redis Streams (thay RabbitMQ, docs/CONTRACTS.md §8.1).
 *
 * <ul>
 *   <li>Phần B: stream {@value #EMAIL_STREAM}, field {@code message} = chuỗi (tương đương queue {@code email.queue}).
 *   <li>Phần C: stream {@value #EMAIL_JSON_STREAM}, field {@code payload} = JSON của {@code OrderEmailMessage}
 *       (tương đương Direct Exchange + {@code email.json.queue}).
 *   <li>Consumer group {@value #GROUP}: message nằm chờ trong stream khi Consumer tắt, bật lại thì nhận tiếp.
 *   <li>Message sai dữ liệu → {@code <stream>:dead} (kèm lý do), không xử lý lại.
 * </ul>
 */
public final class DemoStreams {

  public static final String EMAIL_STREAM = "shopnova:demo:email";
  public static final String EMAIL_JSON_STREAM = "shopnova:demo:email-json";
  public static final String GROUP = "order-service-email";
  public static final String CONSUMER = "email-consumer";
  public static final String FIELD_MESSAGE = "message";
  public static final String FIELD_TYPE = "type";
  public static final String FIELD_PAYLOAD = "payload";
  /** Mỗi stream demo giữ tối đa khoảng chừng này message (XTRIM ~). */
  public static final long MAX_LEN = 1000;

  private DemoStreams() {}

  public static String dead(String stream) {
    return stream + ":dead";
  }
}
