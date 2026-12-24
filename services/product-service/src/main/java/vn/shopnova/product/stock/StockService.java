package vn.shopnova.product.stock;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.common.error.ApiException;

/**
 * Đặt chỗ tồn kho nguyên tử + idempotent cho saga đặt hàng (CONTRACTS.md §3).
 *
 * <ul>
 *   <li>{@link #reserve}: trừ kho mọi item trong 1 transaction (thiếu 1 món → rollback, 400). Gọi
 *       lại cùng reservationId → trả trạng thái hiện có, không trừ lần hai.
 *   <li>{@link #release}: cộng lại kho nếu đang reserved; reservationId chưa từng thấy → ghi bia mộ
 *       "released" để lệnh reserve đến muộn không trừ kho.
 *   <li>{@link #confirm}: order.placed → confirmed.
 * </ul>
 */
@Service
public class StockService {

  private static final Logger log = LoggerFactory.getLogger(StockService.class);
  public static final Duration RESERVATION_TTL = Duration.ofMinutes(15);

  private final JdbcTemplate jdbc;

  public StockService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public record Item(UUID productId, int quantity) {}

  public record Result(UUID reservationId, String status) {}

  /** Gộp item trùng sản phẩm, sắp theo productId (thứ tự khóa cố định để tránh deadlock). */
  static Map<UUID, Integer> merge(List<Item> items) {
    Map<UUID, Integer> merged = new TreeMap<>();
    for (Item i : items) merged.merge(i.productId(), i.quantity(), Integer::sum);
    return merged;
  }

  @Transactional
  public Result reserve(UUID reservationId, List<Item> items) {
    Timestamp now = Timestamp.from(Instant.now());
    // Chèn trước: hai lệnh reserve song song cùng id sẽ xếp hàng ở đây
    int inserted =
        jdbc.update(
            "INSERT INTO stock_reservation (id, status, \"createdAt\", \"updatedAt\") VALUES (?, 'reserved', ?, ?)"
                + " ON CONFLICT (id) DO NOTHING",
            reservationId, now, now);
    if (inserted == 0) {
      String status = currentStatus(reservationId, false);
      if (StockReservation.RELEASED.equals(status)) {
        throw ApiException.conflict("Phiên giữ hàng đã bị hủy hoặc hết hạn, vui lòng đặt hàng lại");
      }
      return new Result(reservationId, status);
    }

    for (Map.Entry<UUID, Integer> e : merge(items).entrySet()) {
      UUID productId = e.getKey();
      int q = e.getValue();
      int updated =
          jdbc.update(
              "UPDATE products SET stock = stock - ?, \"soldCount\" = \"soldCount\" + ?, \"updatedAt\" = now()"
                  + " WHERE id = ? AND stock >= ? AND \"deletedAt\" IS NULL",
              q, q, productId, q);
      if (updated == 0) {
        List<String> names =
            jdbc.queryForList("SELECT name FROM products WHERE id = ? AND \"deletedAt\" IS NULL", String.class, productId);
        if (names.isEmpty()) throw ApiException.badRequest("Không tìm thấy sản phẩm");
        // ApiException (RuntimeException) → rollback toàn bộ, kể cả bản ghi reservation
        throw ApiException.badRequest("Sản phẩm \"" + names.get(0) + "\" vừa hết hàng hoặc không đủ tồn kho");
      }
      jdbc.update(
          "INSERT INTO stock_reservation_item (id, \"reservationId\", \"productId\", quantity) VALUES (?, ?, ?, ?)",
          UUID.randomUUID(), reservationId, productId, q);
    }
    return new Result(reservationId, StockReservation.RESERVED);
  }

  @Transactional
  public Result release(UUID reservationId) {
    String status = currentStatus(reservationId, true);
    if (status == null) {
      Timestamp now = Timestamp.from(Instant.now());
      jdbc.update(
          "INSERT INTO stock_reservation (id, status, \"createdAt\", \"updatedAt\") VALUES (?, 'released', ?, ?)"
              + " ON CONFLICT (id) DO NOTHING",
          reservationId, now, now);
      return new Result(reservationId, "not_found");
    }
    if (!StockReservation.RESERVED.equals(status)) return new Result(reservationId, status);

    jdbc.update(
        "UPDATE products p SET stock = p.stock + i.quantity, \"soldCount\" = p.\"soldCount\" - i.quantity,"
            + " \"updatedAt\" = now() FROM stock_reservation_item i"
            + " WHERE i.\"reservationId\" = ? AND p.id = i.\"productId\"",
        reservationId);
    jdbc.update(
        "UPDATE stock_reservation SET status = 'released', \"updatedAt\" = now() WHERE id = ?", reservationId);
    return new Result(reservationId, StockReservation.RELEASED);
  }

  /** order.placed: reservation → confirmed (đã bị dọn mất thì trừ kho lại, nếu còn đủ). */
  @Transactional
  public void confirm(UUID reservationId) {
    String status = currentStatus(reservationId, true);
    if (status == null) {
      log.warn("order.placed với reservation {} không tồn tại — bỏ qua", reservationId);
      return;
    }
    if (StockReservation.CONFIRMED.equals(status)) return;
    if (StockReservation.RELEASED.equals(status)) {
      log.warn("Reservation {} đã bị giải phóng trước khi đơn được xác nhận — trừ kho lại", reservationId);
      List<Map<String, Object>> items =
          jdbc.queryForList(
              "SELECT \"productId\", quantity FROM stock_reservation_item WHERE \"reservationId\" = ?",
              reservationId);
      for (Map<String, Object> it : items) {
        int q = ((Number) it.get("quantity")).intValue();
        int updated =
            jdbc.update(
                "UPDATE products SET stock = stock - ?, \"soldCount\" = \"soldCount\" + ?, \"updatedAt\" = now()"
                    + " WHERE id = ? AND stock >= ?",
                q, q, it.get("productId"), q);
        if (updated == 0) {
          log.error("Không đủ tồn kho để trừ lại sản phẩm {} (reservation {})", it.get("productId"), reservationId);
        }
      }
    }
    jdbc.update(
        "UPDATE stock_reservation SET status = 'confirmed', \"updatedAt\" = now() WHERE id = ?", reservationId);
  }

  /** Reservation còn "reserved" quá hạn (order-service chết giữa saga). */
  public List<UUID> findExpired(int limit) {
    return jdbc.queryForList(
        "SELECT id FROM stock_reservation WHERE status = 'reserved' AND \"createdAt\" < ? ORDER BY \"createdAt\" LIMIT ?",
        UUID.class,
        Timestamp.from(Instant.now().minus(RESERVATION_TTL)),
        limit);
  }

  private String currentStatus(UUID reservationId, boolean lock) {
    List<String> rows =
        jdbc.queryForList(
            "SELECT status FROM stock_reservation WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
            String.class,
            reservationId);
    return rows.isEmpty() ? null : rows.get(0);
  }
}
