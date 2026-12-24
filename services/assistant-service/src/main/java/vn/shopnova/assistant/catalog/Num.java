package vn.shopnova.assistant.catalog;

import java.math.BigDecimal;

/** Số tiền / điểm cho JSON của trợ lý: như {@code Number(x)} bên NestJS (300000 chứ không phải 300000.00). */
final class Num {
  private Num() {}

  static Number of(BigDecimal v) {
    if (v == null) return null;
    BigDecimal s = v.stripTrailingZeros();
    if (s.scale() <= 0) {
      try {
        return s.longValueExact();
      } catch (ArithmeticException e) {
        return v.doubleValue();
      }
    }
    return v.doubleValue();
  }

  static Number of(double v) {
    if (v == Math.rint(v) && !Double.isInfinite(v) && Math.abs(v) < 1e15) return (long) v;
    return v;
  }
}
