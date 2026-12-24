package vn.shopnova.order.messaging.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Lab 04 phần C: message JSON yêu cầu gửi Email xác nhận đơn hàng. */
public record OrderEmailMessage(
    @NotBlank(message = "orderCode không được để trống") String orderCode,
    @NotBlank(message = "customerName không được để trống") String customerName,
    @NotBlank(message = "email không được để trống") @Email(message = "email không hợp lệ") String email,
    @NotNull(message = "totalAmount không được để trống") @Positive(message = "totalAmount phải lớn hơn 0")
        BigDecimal totalAmount) {

  /** Kiểm tra lại ở phía Consumer (message có thể do client khác XADD thẳng vào stream). */
  @JsonIgnore
  public boolean isValid() {
    return orderCode != null && !orderCode.isBlank()
        && customerName != null && !customerName.isBlank()
        && email != null && email.contains("@")
        && totalAmount != null && totalAmount.signum() > 0;
  }
}
