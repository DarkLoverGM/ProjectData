package vn.shopnova.order.order;

/** Các enum của đơn hàng — tên hằng viết thường để JSON/DB giống hệt bản NestJS. */
public final class OrderEnums {
  private OrderEnums() {}

  public enum OrderStatus { pending, confirmed, shipping, delivered, cancelled }

  public enum PaymentMethod { cod, bank_transfer, momo, vnpay }

  public enum PaymentStatus { unpaid, paid, refunded }

  public enum EscrowStatus { holding, released, refunded }

  public static final String ORDER_STATUS_VALUES = "pending, confirmed, shipping, delivered, cancelled";
  public static final String PAYMENT_METHOD_VALUES = "cod, bank_transfer, momo, vnpay";
  public static final String PAYMENT_STATUS_VALUES = "unpaid, paid, refunded";
}
