package vn.shopnova.order.order;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.common.web.RateLimit;
import vn.shopnova.order.checkout.CheckoutPowService;
import vn.shopnova.order.checkout.CheckoutQueueService;
import vn.shopnova.order.config.OrderProperties;
import vn.shopnova.order.order.OrderDtos.ConfirmDeliveryDto;
import vn.shopnova.order.order.OrderDtos.CreateOrderDto;
import vn.shopnova.order.order.OrderDtos.PaymentWebhookDto;
import vn.shopnova.order.order.OrderDtos.UpdateOrderStatusDto;
import vn.shopnova.order.order.OrderEnums.OrderStatus;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

  private final OrderService orders;
  private final CheckoutPowService pow;
  private final CheckoutQueueService queue;
  private final OrderProperties props;

  public OrderController(OrderService orders, CheckoutPowService pow, CheckoutQueueService queue,
      OrderProperties props) {
    this.orders = orders;
    this.pow = pow;
    this.queue = queue;
    this.props = props;
  }

  /** Cấp Proof-of-Work challenge trước khi đặt hàng (chống bot) */
  @RateLimit(limit = 15, windowMs = 60_000)
  @GetMapping("/pow-challenge")
  public Map<String, Object> powChallenge(@CurrentUser AuthUser user) {
    return pow.issueChallenge(user.id());
  }

  /** Trạng thái hàng đợi đặt hàng (Admin/Staff NOC) */
  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/queue-metrics")
  public Map<String, Object> queueMetrics() {
    return queue.metricsOrUnavailable();
  }

  /** Webhook ngân hàng / SePay / Casso / VNPay / MoMo, xác thực bằng header x-webhook-secret. */
  @Public
  @PostMapping("/payment-webhook")
  public Map<String, Object> paymentWebhook(
      @Valid @RequestBody PaymentWebhookDto dto,
      @RequestHeader(value = "x-webhook-secret", required = false) String secret) {
    String expected = props.paymentWebhookSecret();
    if (expected != null && !expected.equals(secret)) {
      throw ApiException.unauthorized("Sai webhook secret");
    }
    return orders.handlePaymentWebhook(dto);
  }

  /** Rate Limit → PoW → hàng đợi FIFO → saga đặt hàng (+ Idempotency-Key) */
  @RateLimit(limit = 5, windowMs = 60_000)
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public JsonNode create(
      @CurrentUser AuthUser user,
      @Valid @RequestBody CreateOrderDto dto,
      @RequestHeader(value = "idempotency-key", required = false) String idempotencyKey) {
    pow.verifyAndConsume(user.id(), dto.pow());
    return queue.enqueue(user.id(), dto, idempotencyKey);
  }

  @GetMapping("/me")
  public Paginated<OrderView> myOrders(@CurrentUser AuthUser user,
      @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) String status) {
    return orders.findMyOrders(user.id(), parseStatus(status), PageQuery.of(page, limit));
  }

  @Roles({Roles.SELLER, Roles.ADMIN})
  @GetMapping("/seller/mine")
  public Paginated<OrderView> sellerOrders(@CurrentUser AuthUser user,
      @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) String status) {
    return orders.findForSeller(user.id(), parseStatus(status), PageQuery.of(page, limit));
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/stats")
  public Map<String, Object> stats() {
    return orders.stats();
  }

  /** Shipper: đơn sẵn sàng giao + đơn của mình */
  @Roles({Roles.SHIPPER, Roles.ADMIN})
  @GetMapping("/shipper/list")
  public Paginated<OrderView> shipperOrders(@CurrentUser AuthUser user,
      @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) String status) {
    return orders.findForShipper(user.id(), parseStatus(status), PageQuery.of(page, limit));
  }

  /** Shipper: nhận đi giao đơn (confirmed → shipping) */
  @Roles({Roles.SHIPPER, Roles.ADMIN})
  @PatchMapping("/{id}/pickup")
  public OrderView pickup(@CurrentUser AuthUser user, @PathVariable UUID id) {
    return orders.pickupOrder(id, user.id());
  }

  /** Shipper: gửi hình xác nhận giao hàng → delivered + paid */
  @Roles({Roles.SHIPPER, Roles.ADMIN})
  @PatchMapping("/{id}/confirm-delivery")
  public OrderView confirmDelivery(@CurrentUser AuthUser user, @PathVariable UUID id,
      @Valid @RequestBody ConfirmDeliveryDto dto) {
    return orders.confirmDelivery(id, user.id(), user.role(), dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping
  public Paginated<OrderView> findAll(
      @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) String status) {
    return orders.findAll(parseStatus(status), PageQuery.of(page, limit));
  }

  @GetMapping("/{id}")
  public OrderView findOne(@CurrentUser AuthUser user, @PathVariable UUID id) {
    return orders.findOne(id, user.id(), user.role());
  }

  @PatchMapping("/{id}/cancel")
  public OrderView cancel(@CurrentUser AuthUser user, @PathVariable UUID id) {
    return orders.cancel(id, user.id(), user.role());
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/status")
  public OrderView updateStatus(@PathVariable UUID id, @Valid @RequestBody UpdateOrderStatusDto dto) {
    return orders.updateStatus(id, dto);
  }

  /** ?status= như @IsEnum(OrderStatus) của OrderQueryDto. */
  static OrderStatus parseStatus(String status) {
    if (status == null || status.isEmpty()) return null;
    try {
      return OrderStatus.valueOf(status);
    } catch (IllegalArgumentException e) {
      String msg = "status must be one of the following values: " + OrderEnums.ORDER_STATUS_VALUES;
      throw ApiException.withBody(HttpStatus.BAD_REQUEST, msg,
          ErrorBodies.of(HttpStatus.BAD_REQUEST, java.util.List.of(msg)));
    }
  }
}
