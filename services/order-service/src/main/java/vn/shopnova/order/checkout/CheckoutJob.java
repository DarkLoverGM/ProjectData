package vn.shopnova.order.checkout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;
import vn.shopnova.order.order.OrderDtos.CreateOrderDto;

/** Job trong hàng đợi đặt hàng (dto không kèm pow). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CheckoutJob(String jobId, String userId, CreateOrderDto dto, String idempotencyKey, long enqueuedAt) {

  /**
   * Kết quả worker gửi lại cho request HTTP đang chờ: ok → order (JSON), lỗi nghiệp vụ → status +
   * body nguyên văn (giữ đúng mã HTTP và thông báo cho client).
   */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Result(boolean ok, tools.jackson.databind.JsonNode order, int status, Map<String, Object> body) {}
}
