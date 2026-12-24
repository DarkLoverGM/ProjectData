package vn.shopnova.order.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** DTO của module đơn hàng (chuyển từ class-validator sang Jakarta Validation). */
public final class OrderDtos {
  private OrderDtos() {}

  static final String UUID_RE =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

  public record OrderItemDto(
      @NotNull @Pattern(regexp = UUID_RE, message = "must be a UUID") String productId,
      @NotNull @Min(1) Integer quantity) {}

  public record PowSolutionDto(
      @Pattern(regexp = UUID_RE, message = "must be a UUID") String challengeId,
      @Size(min = 1, max = 64) String nonce) {}

  public record CreateOrderDto(
      @NotNull @Size(min = 1, message = "must contain at least 1 elements") List<@NotNull @Valid OrderItemDto> items,
      @NotNull @Size(min = 1, max = 120) String shippingName,
      @NotNull @Size(min = 6, max = 20) String shippingPhone,
      @NotNull @Size(min = 5, max = 300) String shippingAddress,
      @Pattern(regexp = "cod|bank_transfer|momo|vnpay",
          message = "must be one of the following values: " + OrderEnums.PAYMENT_METHOD_VALUES)
      String paymentMethod,
      @Size(min = 1, max = 50) String couponCode,
      String note,
      @Valid PowSolutionDto pow) {

    /** Bản không kèm pow để đưa vào hàng đợi. */
    public CreateOrderDto withoutPow() {
      return new CreateOrderDto(items, shippingName, shippingPhone, shippingAddress, paymentMethod,
          couponCode, note, null);
    }
  }

  public record UpdateOrderStatusDto(
      @Pattern(regexp = "pending|confirmed|shipping|delivered|cancelled",
          message = "must be one of the following values: " + OrderEnums.ORDER_STATUS_VALUES)
      String status,
      @Pattern(regexp = "unpaid|paid|refunded",
          message = "must be one of the following values: " + OrderEnums.PAYMENT_STATUS_VALUES)
      String paymentStatus) {}

  /** deliveryProofUrl được kiểm tra thủ công để giữ đúng thông báo lỗi tiếng Việt của bản NestJS. */
  public record ConfirmDeliveryDto(String deliveryProofUrl, @Size(max = 500) String note) {}

  public record PaymentWebhookDto(
      @Size(min = 1, max = 60) String orderCode,
      String content,
      @NotNull @DecimalMin("0") BigDecimal amount,
      @Size(min = 1, max = 120) String transactionId) {}
}
