package vn.shopnova.common.auth;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Đọc thời lượng kiểu "15m", "1h", "30d", "900s", "900" (giây) như thư viện ms bên Node. */
public final class DurationParser {
  private static final Pattern P = Pattern.compile("^(\\d+)\\s*(ms|s|m|h|d)?$");

  private DurationParser() {}

  public static Duration parse(String value, Duration fallback) {
    if (value == null) return fallback;
    Matcher m = P.matcher(value.trim().toLowerCase());
    if (!m.matches()) return fallback;
    long n = Long.parseLong(m.group(1));
    String unit = m.group(2) == null ? "s" : m.group(2);
    return switch (unit) {
      case "ms" -> Duration.ofMillis(n);
      case "m" -> Duration.ofMinutes(n);
      case "h" -> Duration.ofHours(n);
      case "d" -> Duration.ofDays(n);
      default -> Duration.ofSeconds(n);
    };
  }
}
