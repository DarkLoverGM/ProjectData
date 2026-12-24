package vn.shopnova.order.order;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.common.messaging.RealtimePublisher;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.order.client.CouponClient;
import vn.shopnova.order.client.CustomerClient;
import vn.shopnova.order.client.ProductClient;
import vn.shopnova.order.client.ProductSnapshot;
import vn.shopnova.order.client.ShopClient;
import vn.shopnova.order.messaging.dto.OrderEventMessage;
import vn.shopnova.order.order.OrderAssembler.Rel;
import vn.shopnova.order.order.OrderDtos.ConfirmDeliveryDto;
import vn.shopnova.order.order.OrderDtos.CreateOrderDto;
import vn.shopnova.order.order.OrderDtos.OrderItemDto;
import vn.shopnova.order.order.OrderDtos.PaymentWebhookDto;
import vn.shopnova.order.order.OrderDtos.UpdateOrderStatusDto;
import vn.shopnova.order.order.OrderEnums.EscrowStatus;
import vn.shopnova.order.order.OrderEnums.OrderStatus;
import vn.shopnova.order.order.OrderEnums.PaymentMethod;
import vn.shopnova.order.order.OrderEnums.PaymentStatus;
import vn.shopnova.order.order.OrderPricing.Line;
import vn.shopnova.order.order.OrderPricing.SplitOrder;

@Service
public class OrderService {

  private static final Logger log = LoggerFactory.getLogger(OrderService.class);
  private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");
  private static final Pattern ORDER_CODE_IN_TEXT = Pattern.compile("ORD-[A-Z0-9-]+", Pattern.CASE_INSENSITIVE);
  private static final Pattern URL_LIKE = Pattern.compile(
      "^(?:(?:https?|ftp)://)?(?:[^\\s:@/]+(?::[^\\s:@/]*)?@)?"
          + "(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)*\\.?"
          + "|\\[[0-9A-Fa-f:.]+\\])(?::\\d{1,5})?(?:[/?#]\\S*)?$");
  private static final String PROOF_URL_MSG = "deliveryProofUrl phải là đường dẫn hình ảnh hợp lệ";

  private final OrderRepository orders;
  private final OrderDetailRepository details;
  private final OrderAssembler assembler;
  private final CustomerClient customers;
  private final ProductClient products;
  private final ShopClient shops;
  private final CouponClient coupons;
  private final OutboxEventPublisher outbox;
  private final RealtimePublisher realtime;
  private final ObjectMapper mapper;
  private final TransactionTemplate tx;
  private final SecureRandom random = new SecureRandom();

  public OrderService(OrderRepository orders, OrderDetailRepository details, OrderAssembler assembler,
      CustomerClient customers, ProductClient products, ShopClient shops, CouponClient coupons,
      OutboxEventPublisher outbox, RealtimePublisher realtime,
      ObjectMapper mapper, PlatformTransactionManager txm) {
    this.orders = orders;
    this.details = details;
    this.assembler = assembler;
    this.customers = customers;
    this.products = products;
    this.shops = shops;
    this.coupons = coupons;
    this.outbox = outbox;
    this.realtime = realtime;
    this.mapper = mapper;
    this.tx = new TransactionTemplate(txm);
  }

  // ============================== Đặt hàng (saga, docs/CONTRACTS.md §6) ==============================

  /** Kết quả bước 6 (transaction cục bộ). */
  private record Placed(List<OrderEntity> orders, int earnedPoints) {}

  /**
   * Chạy trong worker của hàng đợi (1 worker toàn cụm nên các đơn được xử lý tuần tự).
   * Trả về đơn đầu tiên + {@code splitOrders} (+ {@code idempotentReplay} khi trả lại đơn cũ).
   */
  public ObjectNode create(String userIdStr, CreateOrderDto dto, String idempotencyKey) {
    UUID userId = UUID.fromString(userIdStr);

    // 1. Idempotency-Key chống tạo đơn trùng khi mạng lag retry
    String key = idempotencyKey == null || idempotencyKey.trim().isEmpty() ? null : idempotencyKey.trim();
    if (key != null) {
      if (key.length() > 100) throw ApiException.badRequest("Idempotency-Key không được dài quá 100 ký tự");
      List<OrderEntity> existing = orders.findByUserIdAndIdempotencyKeyOrderByCreatedAtAsc(userId, key);
      if (!existing.isEmpty()) {
        return withSplit(assembler.many(existing, Rel.ALL), true);
      }
    }

    // 2. Khách hàng (customer-service tự tạo nếu chưa có)
    JsonNode customer = customers.getOrCreateCustomer(userId);
    UUID customerId = UUID.fromString(customer.path("id").asString());

    // 3. Sản phẩm (product-service) → kiểm tra tồn tại/đang bán, tự mua hàng mình, tồn kho; tách đơn theo shop
    Set<UUID> productIds = new LinkedHashSet<>();
    for (OrderItemDto item : dto.items()) productIds.add(UUID.fromString(item.productId()));
    Map<UUID, ProductSnapshot> productById = products.lookupProducts(productIds).stream()
        .filter(ProductSnapshot::isActive)
        .collect(Collectors.toMap(ProductSnapshot::id, Function.identity(), (a, b) -> a));
    OrderPricing.Cart cart = OrderPricing.groupByShop(dto.items(), productById, userId);

    // Mã saga: dùng chung cho giữ lượt mã giảm giá (coupon-service) và đặt chỗ tồn kho (product-service)
    UUID reservationId = UUID.randomUUID();

    // 4. Mã giảm giá (coupon-service): kiểm tra + giữ 1 lượt dùng. 4xx (mã sai/hết lượt/đã dùng) trả nguyên cho client
    UUID couponId = null;
    BigDecimal discount = BigDecimal.ZERO;
    boolean couponHeld = false;
    if (dto.couponCode() != null && !dto.couponCode().trim().isEmpty()) {
      try {
        CouponClient.Redeemed redeemed = coupons.redeem(reservationId, dto.couponCode(), cart.grandSubtotal(), userId);
        couponId = redeemed.couponId();
        discount = redeemed.discountAmount() == null ? BigDecimal.ZERO : redeemed.discountAmount();
        couponHeld = true;
      } catch (ApiException e) {
        // Lỗi mạng/5xx: coupon-service có thể đã giữ lượt rồi mới mất phản hồi → trả lại cho chắc (idempotent)
        if (e.status().is5xxServerError()) releaseCoupon(reservationId);
        throw e;
      }
    }
    List<SplitOrder> splits = OrderPricing.split(cart, discount);

    // 5. Đặt chỗ tồn kho (product-service trừ kho nguyên tử cho cả giỏ; thiếu hàng → 400 trả nguyên cho client)
    try {
      products.reserveStock(reservationId, stockItems(dto.items()));
    } catch (ApiException e) {
      // Lỗi mạng/5xx: có thể product-service đã trừ kho rồi mới mất phản hồi → trả lại cho chắc (idempotent)
      if (e.status().is5xxServerError()) releaseStock(reservationId);
      if (couponHeld) releaseCoupon(reservationId);
      throw e;
    }

    // 6. Transaction cục bộ: orders + order_detail + outbox order.placed
    final UUID appliedCoupon = couponId;
    Placed placed;
    try {
      placed = tx.execute(status ->
          persistOrders(userId, customerId, dto, key, splits, appliedCoupon, reservationId));
    } catch (RuntimeException e) {
      releaseStock(reservationId);
      if (couponHeld) releaseCoupon(reservationId);
      throw e;
    }

    // 7. Realtime order:new cho admin (customer lấy từ bước 2, cập nhật như customer-service sẽ làm)
    JsonNode patchedCustomer = patchCustomer(customer, dto, placed.earnedPoints());
    List<OrderView> views = assembler.many(placed.orders(), Rel.ALL, Map.of(customerId, patchedCustomer));
    for (OrderView v : views) {
      realtime.toAdmins("order:new", v);
    }
    return withSplit(views, false);
  }

  private Placed persistOrders(UUID userId, UUID customerId, CreateOrderDto dto, String key,
      List<SplitOrder> splits, UUID couponId, UUID reservationId) {
    List<OrderEntity> created = new ArrayList<>();
    BigDecimal totalPaidAll = BigDecimal.ZERO;
    PaymentMethod method = dto.paymentMethod() == null ? PaymentMethod.cod : PaymentMethod.valueOf(dto.paymentMethod());
    for (SplitOrder s : splits) {
      OrderEntity o = new OrderEntity();
      o.setOrderCode(uniqueOrderCode());
      o.setCustomerId(customerId);
      o.setUserId(userId);
      o.setShopId(s.shopId());
      o.setCouponId(s.carriesCoupon() ? couponId : null);
      o.setStatus(OrderStatus.pending);
      o.setPaymentMethod(method);
      o.setPaymentStatus(PaymentStatus.unpaid);
      o.setEscrowStatus(EscrowStatus.holding);
      o.setSubtotal(s.subtotal());
      o.setDiscountAmount(s.discountAmount());
      o.setShippingFee(s.shippingFee());
      o.setTotalAmount(s.totalAmount());
      o.setPlatformFee(s.platformFee());
      o.setIdempotencyKey(key);
      o.setReservationId(reservationId);
      o.setShippingName(dto.shippingName().trim());
      o.setShippingPhone(dto.shippingPhone().trim());
      o.setShippingAddress(dto.shippingAddress().trim());
      o.setNote(dto.note() == null ? null : dto.note().trim());
      orders.save(o);
      for (Line l : s.lines()) {
        details.save(new OrderDetail(o.getId(), l.product().id(), l.product().name(), l.product().image(),
            l.unitPrice(), l.quantity(), l.totalPrice()));
      }
      totalPaidAll = totalPaidAll.add(s.totalAmount());
      created.add(o);
    }
    orders.flush(); // có createdAt cho payload
    int earned = OrderPricing.earnedPoints(totalPaidAll);

    List<Map<String, Object>> orderRefs = new ArrayList<>();
    for (OrderEntity o : created) {
      Map<String, Object> ref = new LinkedHashMap<>();
      ref.put("id", o.getId());
      ref.put("orderCode", o.getOrderCode());
      ref.put("createdAt", o.getCreatedAt());
      ref.put("couponId", o.getCouponId());
      orderRefs.add(ref);
    }
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("userId", userId);
    payload.put("customerId", customerId);
    payload.put("reservationId", reservationId);
    payload.put("couponId", couponId);
    payload.put("orderIds", created.stream().map(OrderEntity::getId).toList());
    payload.put("orders", orderRefs);
    payload.put("totalAmount", totalPaidAll);
    payload.put("earnedPoints", earned);
    payload.put("shippingPhone", dto.shippingPhone().trim());
    payload.put("shippingAddress", dto.shippingAddress().trim());
    outbox.publish("order.placed", payload);
    return new Placed(created, earned);
  }

  /** Bù trừ saga: trả lại kho đã đặt chỗ. Lỗi thì product-service tự release sau 15 phút. */
  private void releaseStock(UUID reservationId) {
    try {
      products.releaseStock(reservationId);
    } catch (RuntimeException e) {
      log.error("Không trả lại được kho cho reservation {} (product-service sẽ tự release sau 15 phút): {}",
          reservationId, e.getMessage());
    }
  }

  /** Bù trừ saga: trả lại lượt dùng mã. Lỗi thì coupon-service tự trả lượt "reserved" treo sau 15 phút. */
  private void releaseCoupon(UUID reservationId) {
    try {
      coupons.release(reservationId);
    } catch (RuntimeException e) {
      log.error("Không trả lại được lượt dùng mã cho reservation {} (coupon-service sẽ tự trả sau 15 phút): {}",
          reservationId, e.getMessage());
    }
  }

  /** Gộp số lượng theo sản phẩm (giỏ có thể chứa 1 sản phẩm nhiều dòng). */
  static List<ProductClient.StockItem> stockItems(List<OrderItemDto> items) {
    Map<UUID, Integer> qty = new LinkedHashMap<>();
    for (OrderItemDto i : items) qty.merge(UUID.fromString(i.productId()), i.quantity(), Integer::sum);
    return qty.entrySet().stream().map(e -> new ProductClient.StockItem(e.getKey(), e.getValue())).toList();
  }

  /** Customer sau khi customer-service xử lý order.placed (phone/address nếu trống, cộng điểm). */
  private JsonNode patchCustomer(JsonNode customer, CreateOrderDto dto, int earned) {
    if (!(customer instanceof ObjectNode obj)) return customer;
    ObjectNode c = obj.deepCopy();
    if (c.path("phone").isNull() || c.path("phone").isMissingNode()) c.put("phone", dto.shippingPhone().trim());
    if (c.path("address").isNull() || c.path("address").isMissingNode()) c.put("address", dto.shippingAddress().trim());
    c.put("loyaltyPoints", c.path("loyaltyPoints").asInt(0) + earned);
    c.remove("cartItems");
    return c;
  }

  private ObjectNode withSplit(List<OrderView> views, boolean replay) {
    ObjectNode first = mapper.valueToTree(views.get(0));
    ArrayNode split = mapper.valueToTree(views);
    first.set("splitOrders", split);
    if (replay) first.put("idempotentReplay", true);
    return first;
  }

  private String uniqueOrderCode() {
    for (int i = 0; i < 10; i++) {
      String code = generateOrderCode();
      if (!orders.existsByOrderCode(code)) return code;
    }
    return generateOrderCode();
  }

  /** ORD-yyyyMMdd-XXXXX (5 ký tự base36 in hoa). */
  String generateOrderCode() {
    String alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    StringBuilder rand = new StringBuilder();
    for (int i = 0; i < 5; i++) rand.append(alphabet.charAt(random.nextInt(alphabet.length())));
    return "ORD-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + rand;
  }

  // ============================== Đọc đơn ==============================

  public Paginated<OrderView> findForSeller(String ownerId, OrderStatus status, PageQuery q) {
    JsonNode shop = shops.findShopByOwner(UUID.fromString(ownerId));
    if (shop == null || shop.path("id").isMissingNode() || shop.path("id").isNull()) return Paginated.empty(q);
    UUID shopId = UUID.fromString(shop.path("id").asString());
    return page(orders.findByShop(shopId, status, q.pageable(NEWEST_FIRST)), Rel.ALL, q);
  }

  public Paginated<OrderView> findMyOrders(String userId, OrderStatus status, PageQuery q) {
    return page(orders.findByUser(UUID.fromString(userId), status, q.pageable(NEWEST_FIRST)),
        new Rel(false, true, true), q);
  }

  public Paginated<OrderView> findAll(OrderStatus status, PageQuery q) {
    return page(orders.findAllByStatus(status, q.pageable(NEWEST_FIRST)), Rel.ALL, q);
  }

  /** Đơn sẵn sàng giao (confirmed, chưa có shipper) + đơn shipper này đang/đã giao. */
  public Paginated<OrderView> findForShipper(String shipperId, OrderStatus status, PageQuery q) {
    return page(orders.findForShipper(UUID.fromString(shipperId), status, q.pageable(NEWEST_FIRST)),
        new Rel(true, false, true), q);
  }

  private Paginated<OrderView> page(Page<OrderEntity> p, Rel rel, PageQuery q) {
    return Paginated.of(assembler.many(p.getContent(), rel), p.getTotalElements(), q);
  }

  public OrderView findOne(UUID id, String userId, String role) {
    OrderEntity o = loadAndCheckOwner(id, userId, role);
    return assembler.one(o, Rel.ALL);
  }

  private OrderEntity loadAndCheckOwner(UUID id, String userId, String role) {
    OrderEntity o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
    boolean owner = o.getUserId() != null && o.getUserId().toString().equals(userId);
    if (!owner && !Roles.ADMIN.equals(role) && !Roles.STAFF.equals(role)) {
      throw ApiException.forbidden("Bạn không có quyền xem đơn hàng này");
    }
    return o;
  }

  public Map<String, Object> stats() {
    long totalOrders = orders.count();
    long pendingOrders = orders.countByStatus(OrderStatus.pending);
    BigDecimal revenue = orders.sumRevenue(OrderStatus.cancelled);
    long totalProducts = products.countProducts();
    long totalCustomers = customers.countCustomers();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("totalRevenue", revenue == null ? BigDecimal.ZERO : revenue);
    out.put("totalOrders", totalOrders);
    out.put("pendingOrders", pendingOrders);
    out.put("totalProducts", totalProducts);
    out.put("totalCustomers", totalCustomers);
    return out;
  }

  // ============================== Thay đổi trạng thái ==============================

  /**
   * Hủy đơn pending: phát order.cancelled — product-service trả kho, coupon-service trả lượt dùng mã
   * (nếu đơn này giữ mã của saga {@code reservationId}).
   */
  public OrderView cancel(UUID id, String userId, String role) {
    OrderEntity o = loadAndCheckOwner(id, userId, role);
    String notPending = "Chỉ có thể hủy đơn hàng đang ở trạng thái chờ xác nhận";
    if (o.getStatus() != OrderStatus.pending) throw ApiException.badRequest(notPending);

    tx.executeWithoutResult(status -> {
      // Có điều kiện để 2 request hủy cùng lúc không trả kho 2 lần
      if (orders.transition(id, OrderStatus.pending, OrderStatus.cancelled, Instant.now()) == 0) {
        throw ApiException.badRequest(notPending);
      }
      List<Map<String, Object>> items = new ArrayList<>();
      for (OrderDetail d : details.findByOrderIdOrderByCreatedAtAsc(id)) {
        if (d.getProductId() == null) continue;
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("productId", d.getProductId());
        item.put("quantity", d.getQuantity());
        items.add(item);
      }
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("orderId", id);
      payload.put("userId", o.getUserId());
      payload.put("couponId", o.getCouponId());
      payload.put("reservationId", o.getReservationId());
      payload.put("items", items);
      outbox.publish("order.cancelled", payload);
    });
    return findOne(id, userId, role);
  }

  public OrderView updateStatus(UUID id, UpdateOrderStatusDto dto) {
    tx.executeWithoutResult(status -> {
      OrderEntity o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
      if (dto.status() != null) o.setStatus(OrderStatus.valueOf(dto.status()));
      if (dto.paymentStatus() != null) o.setPaymentStatus(PaymentStatus.valueOf(dto.paymentStatus()));
      if (OrderStatus.delivered.name().equals(dto.status()) && dto.paymentStatus() == null) {
        o.setPaymentStatus(PaymentStatus.paid);
      }
      orders.saveAndFlush(o);
    });
    return emitUpdated(id);
  }

  /** Shipper nhận đi giao đơn (confirmed → shipping). */
  public OrderView pickupOrder(UUID id, String shipperId) {
    OrderEntity o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
    String notConfirmed = "Chỉ có thể nhận giao đơn hàng đang ở trạng thái Đã xác nhận";
    String taken = "Đơn hàng này đã có shipper khác nhận";
    if (o.getStatus() != OrderStatus.confirmed) throw ApiException.badRequest(notConfirmed);
    UUID sid = UUID.fromString(shipperId);
    if (o.getShipperId() != null && !o.getShipperId().equals(sid)) throw ApiException.badRequest(taken);

    Integer n = tx.execute(status -> orders.pickup(id, sid, Instant.now()));
    if (n == null || n == 0) {
      // Bị shipper khác nhận / đổi trạng thái ngay trước đó
      OrderEntity now = orders.findById(id).orElseThrow();
      if (now.getStatus() != OrderStatus.confirmed) throw ApiException.badRequest(notConfirmed);
      throw ApiException.badRequest(taken);
    }
    return emitUpdated(id);
  }

  /**
   * Shipper gửi ảnh bằng chứng → delivered + paid + escrow released; outbox order.delivered để
   * shop-service cộng tiền (subtotal − platformFee) vào ví shop.
   */
  public OrderView confirmDelivery(UUID id, String shipperId, String role, ConfirmDeliveryDto dto) {
    if (dto == null || dto.deliveryProofUrl() == null || !URL_LIKE.matcher(dto.deliveryProofUrl()).matches()) {
      throw ApiException.withBody(HttpStatus.BAD_REQUEST, PROOF_URL_MSG,
          ErrorBodies.of(HttpStatus.BAD_REQUEST, List.of(PROOF_URL_MSG)));
    }
    tx.executeWithoutResult(status -> {
      OrderEntity o = orders.findByIdForUpdate(id)
          .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
      if (o.getStatus() != OrderStatus.shipping && o.getStatus() != OrderStatus.confirmed) {
        throw ApiException.badRequest("Chỉ có thể xác nhận giao hàng cho đơn đang giao hoặc đã xác nhận");
      }
      UUID sid = UUID.fromString(shipperId);
      if (o.getShipperId() != null && !o.getShipperId().equals(sid) && !Roles.ADMIN.equals(role)) {
        throw ApiException.forbidden("Bạn không phải shipper phụ trách đơn hàng này");
      }
      boolean alreadyReleased = o.getEscrowStatus() == EscrowStatus.released;
      if (o.getShipperId() == null) o.setShipperId(sid);
      o.setStatus(OrderStatus.delivered);
      o.setPaymentStatus(PaymentStatus.paid);
      o.setEscrowStatus(EscrowStatus.released);
      o.setDeliveryProofUrl(dto.deliveryProofUrl().trim());
      o.setDeliveredAt(Instant.now());
      if (dto.note() != null && !dto.note().isEmpty()) {
        String shipperNote = "[Shipper]: " + dto.note().trim();
        o.setNote(o.getNote() == null || o.getNote().isEmpty() ? shipperNote : o.getNote() + "\n" + shipperNote);
      }
      orders.saveAndFlush(o);

      // Giải ngân tiền vào ví Shop C2C đúng 1 lần (escrow chưa released)
      if (!alreadyReleased) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", o.getId());
        payload.put("userId", o.getUserId());
        payload.put("shopId", o.getShopId());
        payload.put("sellerPayout", o.getShopId() == null ? BigDecimal.ZERO
            : OrderPricing.sellerPayout(o.getSubtotal(), o.getPlatformFee()));
        payload.put("productIds", details.findByOrderIdOrderByCreatedAtAsc(o.getId()).stream()
            .map(OrderDetail::getProductId).filter(java.util.Objects::nonNull).distinct().toList());
        outbox.publish("order.delivered", payload);
      }
    });
    return emitUpdated(id);
  }

  /**
   * Webhook thanh toán (SePay / Casso / VietQR / VNPay / MoMo): đủ tiền → paymentStatus = paid.
   * Việc xác nhận đơn do job auto-confirm làm sau.
   */
  public Map<String, Object> handlePaymentWebhook(PaymentWebhookDto dto) {
    String orderCode = dto.orderCode() == null ? "" : dto.orderCode().trim().toUpperCase();
    if (orderCode.isEmpty() && dto.content() != null) {
      Matcher m = ORDER_CODE_IN_TEXT.matcher(dto.content());
      if (m.find()) orderCode = m.group().toUpperCase();
    }
    if (orderCode.isEmpty()) {
      throw ApiException.badRequest("Không tìm thấy mã đơn hàng (ORD-...) trong thông tin thanh toán");
    }
    final String code = orderCode;
    OrderEntity o = orders.findByOrderCode(code)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng " + code));
    if (o.getStatus() == OrderStatus.cancelled) {
      throw ApiException.badRequest("Đơn hàng đã bị hủy, không thể thanh toán");
    }
    Map<String, Object> out = new LinkedHashMap<>();
    if (o.getPaymentStatus() == PaymentStatus.paid) {
      out.put("alreadyPaid", true);
      out.put("order", assembler.one(o, Rel.ALL));
      return out;
    }
    BigDecimal expected = o.getTotalAmount();
    if (dto.amount().compareTo(expected) < 0) {
      throw ApiException.badRequest("Số tiền nhận được (" + OrderPricing.formatVnd(dto.amount())
          + "đ) nhỏ hơn tổng đơn (" + OrderPricing.formatVnd(expected) + "đ)");
    }
    tx.executeWithoutResult(status -> {
      OrderEntity e = orders.findById(o.getId()).orElseThrow();
      e.setPaymentStatus(PaymentStatus.paid);
      String txn = dto.transactionId() == null ? "" : dto.transactionId().trim();
      e.setPaymentTransactionId(txn.isEmpty()
          ? "TXN-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase() : txn);
      e.setPaidAt(Instant.now());
      orders.saveAndFlush(e);
    });
    out.put("alreadyPaid", false);
    out.put("order", emitUpdated(o.getId()));
    return out;
  }

  /** Đơn pending không hoạt động quá idle → confirmed (chạy mỗi phút, an toàn khi nhiều instance). */
  public int autoConfirmIdleOrders(Duration idle) {
    List<UUID> ids = orders.findIdlePendingIds(Instant.now().minus(idle));
    if (ids.isEmpty()) return 0;
    List<UUID> confirmed = new ArrayList<>();
    for (UUID id : ids) {
      Integer n = tx.execute(s -> orders.transition(id, OrderStatus.pending, OrderStatus.confirmed, Instant.now()));
      if (n != null && n > 0) confirmed.add(id);
    }
    if (confirmed.isEmpty()) return 0;
    for (OrderView v : assembler.many(orders.findAllById(confirmed), Rel.ALL)) emit(v);
    return confirmed.size();
  }

  private OrderView emitUpdated(UUID id) {
    OrderView v = assembler.one(orders.findById(id).orElseThrow(), Rel.ALL);
    emit(v);
    return v;
  }

  private void emit(OrderView v) {
    realtime.toAdmins("order:updated", v);
    if (v.userId != null) realtime.toUser(v.userId.toString(), "order:updated", v);
    publishStatusChanged(v);
  }

  /**
   * Lab 04 (Redis Streams thay RabbitMQ): ghi outbox {@code order.status-changed} ngay sau khi thay đổi đã
   * commit; relay đẩy lên {@code shopnova:events}, notification-service tạo thông báo cho khách.
   * Đặt hàng / hủy đơn đã có {@code order.placed} / {@code order.cancelled} trong cùng transaction.
   * Ghi outbox lỗi chỉ ghi log, không làm hỏng thao tác chính (đã commit).
   */
  private void publishStatusChanged(OrderView v) {
    if (v == null || v.id == null) return;
    try {
      OrderEventMessage event = OrderEventMessage.of(OrderEventMessage.STATUS_CHANGED, v);
      tx.executeWithoutResult(s -> outbox.publish(OrderEventMessage.STATUS_CHANGED, event));
    } catch (RuntimeException e) {
      log.warn("Không ghi được sự kiện order.status-changed của đơn {}: {}", v.orderCode, e.getMessage());
    }
  }

  // ============================== API nội bộ ==============================

  @Transactional(readOnly = true)
  public OrderView getInternal(UUID id) {
    OrderEntity o = orders.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn hàng"));
    return assembler.one(o, new Rel(false, true, true));
  }

  @Transactional(readOnly = true)
  public boolean purchased(UUID userId, UUID productId) {
    return orders.hasDeliveredProduct(userId, productId);
  }

  @Transactional(readOnly = true)
  public List<OrderView> byCustomer(UUID customerId) {
    return assembler.many(orders.findByCustomerIdOrderByCreatedAtDesc(customerId), Rel.NONE);
  }
}
