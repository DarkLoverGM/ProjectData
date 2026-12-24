package vn.shopnova.assistant.catalog;

import tools.jackson.databind.JsonNode;

/** Đọc tham số công cụ do Gemini sinh ra (lỏng như hàm str/num bên NestJS). */
final class Args {
  private Args() {}

  /** Chuỗi đã trim, null nếu không phải chuỗi hoặc rỗng. */
  static String str(JsonNode v) {
    if (v == null || !v.isString()) return null;
    return trimToNull(v.asString());
  }

  static String trimToNull(String s) {
    if (s == null) return null;
    String t = s.trim();
    return t.isEmpty() ? null : t;
  }

  /** Số hữu hạn (number hoặc chuỗi số như Number("5")), null nếu không đọc được. */
  static Double num(JsonNode v) {
    if (v == null) return null;
    double d;
    if (v.isNumber()) {
      d = v.asDouble();
    } else if (v.isString()) {
      String t = v.asString().trim();
      if (t.isEmpty()) {
        d = 0;
      } else {
        try {
          d = Double.parseDouble(t);
        } catch (NumberFormatException e) {
          return null;
        }
      }
    } else {
      return null;
    }
    return Double.isFinite(d) ? d : null;
  }
}
