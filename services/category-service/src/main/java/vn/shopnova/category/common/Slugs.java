package vn.shopnova.category.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Các tiện ích chuỗi dùng chung (giống hàm slugify / isUuid bên NestJS). */
public final class Slugs {
  private Slugs() {}

  private static final Pattern MARKS = Pattern.compile("[\\u0300-\\u036f]");
  private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
  private static final Pattern EDGE_DASH = Pattern.compile("^-+|-+$");
  public static final String UUID_REGEX =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";
  private static final Pattern UUID_RE = Pattern.compile(UUID_REGEX);

  public static String slugify(String text) {
    if (text == null) return "";
    String s = Normalizer.normalize(text, Normalizer.Form.NFD);
    s = MARKS.matcher(s).replaceAll("");
    s = s.replace("đ", "d").replace("Đ", "d").toLowerCase(Locale.ROOT);
    s = NON_ALNUM.matcher(s).replaceAll("-");
    return EDGE_DASH.matcher(s).replaceAll("");
  }

  /** {@code Date.now().toString(36)} */
  public static String base36Now() {
    return Long.toString(System.currentTimeMillis(), 36);
  }

  public static boolean isUuid(String s) {
    return s != null && UUID_RE.matcher(s).matches();
  }

  /** Chuỗi UUID đã kiểm tra định dạng (hoặc null). */
  public static java.util.UUID uuidOrNull(String s) {
    return s == null ? null : java.util.UUID.fromString(s);
  }
}
