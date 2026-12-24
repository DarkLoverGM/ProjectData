package vn.shopnova.cart.cart;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Giữ ngữ nghĩa "mảng có thứ tự" của giỏ hàng NestJS khi lưu thành nhiều dòng sắp theo
 * {@code createdAt}. Logic thuần, không I/O.
 */
public final class CartOrdering {

  private CartOrdering() {}

  /**
   * true nếu danh sách mới chỉ là "giữ nguyên thứ tự các dòng cũ còn lại + thêm dòng mới vào cuối"
   * (đúng với thêm / sửa số lượng / xóa / gộp giỏ). Khi đó dòng cũ giữ nguyên {@code createdAt},
   * dòng mới nhận mốc sau cùng. Ngược lại (PUT ghi đè với thứ tự khác) phải gán lại mốc cho mọi dòng.
   *
   * @param current productId theo thứ tự hiện tại
   * @param next productId theo thứ tự mới
   */
  public static boolean isAppendOnly(List<String> current, List<String> next) {
    Set<String> existing = new HashSet<>(current);
    Set<String> nextSet = new HashSet<>(next);
    List<String> retained = current.stream().filter(nextSet::contains).toList();
    int pos = 0;
    boolean seenNew = false;
    for (String id : next) {
      if (existing.contains(id)) {
        if (seenNew) return false;
        if (pos >= retained.size() || !retained.get(pos).equals(id)) return false;
        pos++;
      } else {
        seenNew = true;
      }
    }
    return true;
  }

  /**
   * Mốc bắt đầu cho các dòng được (gán lại) thứ tự: sau mọi dòng hiện có và không trước "bây giờ",
   * làm tròn micro giây (độ chính xác của timestamptz).
   */
  public static Instant startAfter(Instant lastExisting, Instant now) {
    Instant base = now.truncatedTo(ChronoUnit.MICROS);
    if (lastExisting != null) {
      Instant after = lastExisting.truncatedTo(ChronoUnit.MICROS).plus(1, ChronoUnit.MICROS);
      if (after.isAfter(base)) base = after;
    }
    return base;
  }

  /** Mốc thứ {@code k} (mỗi dòng cách nhau 1 micro giây). */
  public static Instant nth(Instant base, int k) {
    return base.plus(k, ChronoUnit.MICROS);
  }
}
