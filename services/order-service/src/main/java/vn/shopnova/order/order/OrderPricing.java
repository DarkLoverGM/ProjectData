package vn.shopnova.order.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.order.client.ProductSnapshot;
import vn.shopnova.order.order.OrderDtos.OrderItemDto;

/**
 * Logic thuần của đặt hàng (không đụng DB/mạng): kiểm tra giỏ, tách đơn C2C theo shop,
 * phí ship, phí sàn 5%, mã giảm giá áp cho đơn tách đầu tiên, điểm thưởng.
 */
public final class OrderPricing {

  private OrderPricing() {}

  public static final BigDecimal FREE_SHIP_THRESHOLD = BigDecimal.valueOf(500_000);
  public static final BigDecimal SHIPPING_FEE = BigDecimal.valueOf(30_000);
  public static final BigDecimal PLATFORM_FEE_RATE = new BigDecimal("0.05");
  public static final BigDecimal POINT_UNIT = BigDecimal.valueOf(10_000);

  public record Line(ProductSnapshot product, BigDecimal unitPrice, int quantity, BigDecimal totalPrice) {}

  /** Nhóm hàng của một shop (shopId = null: hàng của Sàn). */
  public record Group(UUID shopId, List<Line> lines) {
    public BigDecimal subtotal() {
      return lines.stream().map(Line::totalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
  }

  public record Cart(List<Group> groups, BigDecimal grandSubtotal) {}

  public record SplitOrder(
      UUID shopId,
      List<Line> lines,
      BigDecimal subtotal,
      BigDecimal discountAmount,
      BigDecimal shippingFee,
      BigDecimal totalAmount,
      BigDecimal platformFee,
      boolean carriesCoupon) {}

  /**
   * Kiểm tra từng món (tồn tại & đang bán, không tự mua hàng của shop mình, đủ tồn kho) rồi gom
   * theo shop theo thứ tự xuất hiện đầu tiên trong giỏ.
   *
   * @param products sản phẩm đang bán (isActive) theo id
   */
  public static Cart groupByShop(List<OrderItemDto> items, Map<UUID, ProductSnapshot> products, UUID userId) {
    BigDecimal grand = BigDecimal.ZERO;
    Map<UUID, List<Line>> grouped = new LinkedHashMap<>(); // khóa null = hàng của Sàn
    for (OrderItemDto item : items) {
      ProductSnapshot p = products.get(UUID.fromString(item.productId()));
      if (p == null) {
        throw ApiException.badRequest("Sản phẩm không tồn tại hoặc đã ngừng bán");
      }
      // Chống Seller tự mua sản phẩm của chính mình để buff đơn / buff sao
      if (p.shopOwnerId() != null && p.shopOwnerId().equals(userId)) {
        throw ApiException.badRequest(
            "Bạn không thể tự mua sản phẩm \"" + p.name() + "\" thuộc gian hàng của chính mình");
      }
      if (p.stock() < item.quantity()) {
        throw ApiException.badRequest(
            "Sản phẩm \"" + p.name() + "\" chỉ còn " + p.stock() + " sản phẩm trong kho");
      }
      BigDecimal unit = p.effectivePrice();
      BigDecimal total = unit.multiply(BigDecimal.valueOf(item.quantity()));
      grand = grand.add(total);
      grouped.computeIfAbsent(p.shopId(), k -> new ArrayList<>())
          .add(new Line(p, unit, item.quantity(), total));
    }
    List<Group> groups = new ArrayList<>();
    grouped.forEach((shopId, lines) -> groups.add(new Group(shopId, lines)));
    return new Cart(groups, grand);
  }

  /** Tính tiền từng đơn tách: mã giảm giá chỉ áp vào đơn đầu tiên (tối đa bằng subtotal của đơn đó). */
  public static List<SplitOrder> split(Cart cart, BigDecimal totalDiscount) {
    BigDecimal discountTotal = totalDiscount == null ? BigDecimal.ZERO : totalDiscount;
    List<SplitOrder> out = new ArrayList<>();
    boolean first = true;
    for (Group g : cart.groups()) {
      BigDecimal subtotal = g.subtotal();
      BigDecimal discount = first ? subtotal.min(discountTotal) : BigDecimal.ZERO;
      BigDecimal shipping = shippingFee(subtotal);
      BigDecimal total = subtotal.subtract(discount).add(shipping).max(BigDecimal.ZERO);
      BigDecimal platformFee = platformFee(g.shopId(), subtotal);
      out.add(new SplitOrder(g.shopId(), g.lines(), subtotal, discount, shipping, total, platformFee, first));
      first = false;
    }
    return out;
  }

  /** Miễn phí ship cho đơn tách từ 500.000đ, ngược lại 30.000đ. */
  public static BigDecimal shippingFee(BigDecimal subtotal) {
    return subtotal.compareTo(FREE_SHIP_THRESHOLD) >= 0 ? BigDecimal.ZERO : SHIPPING_FEE;
  }

  /** Phí hoa hồng sàn 5% (làm tròn) cho đơn C2C của shop; hàng của Sàn = 0. */
  public static BigDecimal platformFee(UUID shopId, BigDecimal subtotal) {
    if (shopId == null) return BigDecimal.ZERO;
    return subtotal.multiply(PLATFORM_FEE_RATE).setScale(0, RoundingMode.HALF_UP);
  }

  /** 1 điểm cho mỗi 10.000đ thực trả (cộng mọi đơn tách). */
  public static int earnedPoints(BigDecimal totalPaidAll) {
    return totalPaidAll.divide(POINT_UNIT, 0, RoundingMode.FLOOR).intValue();
  }

  /** Tiền giải ngân cho shop khi giao thành công: subtotal − platformFee (không âm). */
  public static BigDecimal sellerPayout(BigDecimal subtotal, BigDecimal platformFee) {
    return subtotal.subtract(Objects.requireNonNullElse(platformFee, BigDecimal.ZERO)).max(BigDecimal.ZERO);
  }

  /** Giống Number.toLocaleString('vi-VN'): 1234567.5 → "1.234.567,5" (thông báo webhook thanh toán). */
  public static String formatVnd(BigDecimal amount) {
    java.text.DecimalFormatSymbols sym = new java.text.DecimalFormatSymbols(java.util.Locale.ROOT);
    sym.setGroupingSeparator('.');
    sym.setDecimalSeparator(',');
    java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.###", sym);
    f.setRoundingMode(RoundingMode.HALF_EVEN);
    return f.format(amount);
  }
}
