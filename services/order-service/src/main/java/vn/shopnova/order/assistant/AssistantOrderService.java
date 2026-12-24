package vn.shopnova.order.assistant;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.order.order.OrderDetail;
import vn.shopnova.order.order.OrderDetailRepository;
import vn.shopnova.order.order.OrderEntity;
import vn.shopnova.order.order.OrderEnums.OrderStatus;
import vn.shopnova.order.order.OrderEnums.PaymentMethod;
import vn.shopnova.order.order.OrderEnums.PaymentStatus;
import vn.shopnova.order.order.OrderRepository;

/**
 * Dữ liệu đơn hàng cho các công cụ của trợ lý AI (port từ order-service v1). Dữ liệu cá nhân luôn giới hạn
 * theo userId do assistant-service truyền (lấy từ token). Chỉ đọc bảng của order-service: tóm tắt đơn trả
 * {@code shopId}, assistant tự đổi sang tên shop (shop-service).
 */
@Service
public class AssistantOrderService {

  private final OrderRepository orders;
  private final OrderDetailRepository details;

  public AssistantOrderService(OrderRepository orders, OrderDetailRepository details) {
    this.orders = orders;
    this.details = details;
  }

  /** Số như {@code Number(x)} bên NestJS: 300000 chứ không phải 300000.00. */
  static Number num(BigDecimal v) {
    if (v == null) return null;
    BigDecimal s = v.stripTrailingZeros();
    if (s.scale() <= 0) return s.longValue();
    return v.doubleValue();
  }

  private static String plain(BigDecimal v) {
    return v.stripTrailingZeros().toPlainString();
  }

  /** Công cụ get_my_orders: {totalOrders, items}. Trạng thái không hợp lệ → không có đơn nào. */
  @Transactional(readOnly = true)
  public Map<String, Object> myOrders(UUID userId, String status, int limit) {
    Map<String, Object> res = new LinkedHashMap<>();
    OrderStatus st = null;
    if (status != null && !status.isBlank()) {
      try {
        st = OrderStatus.valueOf(status.trim());
      } catch (IllegalArgumentException e) {
        res.put("totalOrders", 0);
        res.put("items", List.of());
        return res;
      }
    }
    Page<OrderEntity> page =
        orders.findByUser(userId, st, PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "createdAt")));
    res.put("totalOrders", page.getTotalElements());
    res.put("items", summarize(page.getContent(), false));
    return res;
  }

  /** Công cụ get_order_by_code (kèm id để đề xuất hủy đơn / khiếu nại); null nếu không phải đơn của user. */
  @Transactional(readOnly = true)
  public Map<String, Object> orderByCode(UUID userId, String code) {
    OrderEntity o = orders.findByOrderCode(code.trim().toUpperCase()).orElse(null);
    if (o == null || !userId.equals(o.getUserId())) return null;
    return summarize(List.of(o), true).get(0);
  }

  /** Mã đơn của các đơn (cho danh sách khiếu nại); id không tồn tại bị bỏ qua. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> codes(Collection<UUID> ids) {
    List<Map<String, Object>> out = new ArrayList<>();
    if (ids.isEmpty()) return out;
    for (OrderEntity o : orders.findAllById(ids)) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", o.getId());
      m.put("orderCode", o.getOrderCode());
      out.add(m);
    }
    return out;
  }

  List<Map<String, Object>> summarize(List<OrderEntity> list, boolean withId) {
    if (list.isEmpty()) return List.of();
    Map<UUID, List<OrderDetail>> byOrder = new LinkedHashMap<>();
    for (OrderDetail d : details.findByOrderIdInOrderByCreatedAtAsc(list.stream().map(OrderEntity::getId).toList())) {
      byOrder.computeIfAbsent(d.getOrderId(), k -> new ArrayList<>()).add(d);
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (OrderEntity o : list) out.add(summary(o, byOrder.getOrDefault(o.getId(), List.of()), withId));
    return out;
  }

  static Map<String, Object> summary(OrderEntity o, List<OrderDetail> lines, boolean withId) {
    List<String> nextSteps = new ArrayList<>();
    if (o.getStatus() == OrderStatus.pending) {
      nextSteps.add("Có thể hủy đơn tại /orders (chỉ khi đơn còn chờ xác nhận).");
    }
    if (o.getPaymentStatus() == PaymentStatus.unpaid
        && o.getPaymentMethod() == PaymentMethod.bank_transfer
        && o.getStatus() != OrderStatus.cancelled) {
      nextSteps.add(
          "Chưa nhận được tiền: chuyển khoản đủ " + plain(o.getTotalAmount()) + "đ với nội dung chứa mã "
              + o.getOrderCode() + " (quét VietQR tại /orders).");
    }
    if (o.getStatus() == OrderStatus.delivered) {
      nextSteps.add("Có thể đánh giá sản phẩm; nếu hàng lỗi/sai thì gửi khiếu nại tại /complaints.");
    }
    Map<String, Object> m = new LinkedHashMap<>();
    if (withId) m.put("id", o.getId());
    m.put("orderCode", o.getOrderCode());
    m.put("createdAt", o.getCreatedAt());
    m.put("status", o.getStatus());
    m.put("paymentMethod", o.getPaymentMethod());
    m.put("paymentStatus", o.getPaymentStatus());
    m.put("paidAt", o.getPaidAt());
    m.put("escrowStatus", o.getEscrowStatus());
    m.put("subtotal", num(o.getSubtotal()));
    m.put("discountAmount", num(o.getDiscountAmount()));
    m.put("shippingFee", num(o.getShippingFee()));
    m.put("totalAmount", num(o.getTotalAmount()));
    // Tên shop thuộc shop-service: assistant đổi shopId -> "shop" (null = đơn của Sàn)
    m.put("shopId", o.getShopId());
    m.put("shipperAssigned", o.getShipperId() != null);
    m.put("deliveredAt", o.getDeliveredAt());
    List<Map<String, Object>> items = new ArrayList<>();
    for (OrderDetail d : lines) {
      Map<String, Object> i = new LinkedHashMap<>();
      i.put("name", d.getProductName());
      i.put("quantity", d.getQuantity());
      i.put("unitPrice", num(d.getUnitPrice()));
      items.add(i);
    }
    m.put("items", items);
    m.put("nextSteps", nextSteps);
    return m;
  }
}
