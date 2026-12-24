package vn.shopnova.product;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.product.ref.SpecField;
import vn.shopnova.common.error.ApiException;

/** Kiểm tra / chuẩn hóa thông số sản phẩm và đọc bộ lọc {@code specs} (port từ product-specs.ts). */
public final class ProductSpecs {
  private ProductSpecs() {}

  public static final int MAX_TEXT_LENGTH = 200;
  private static final ObjectMapper JSON = JsonMapper.builder().build();
  private static final Pattern DECIMAL =
      Pattern.compile("^[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?$");
  private static final Pattern SPACES = Pattern.compile("(?U)\\s+");

  /**
   * Kiểm tra và chuẩn hóa thông số theo mẫu của danh mục.
   *
   * <ul>
   *   <li>strict = true (người dùng gửi specs): key lạ, giá trị sai kiểu hoặc thiếu thông số bắt
   *       buộc đều báo lỗi 400.
   *   <li>strict = false (chỉ đổi danh mục, giữ specs cũ): bỏ những giá trị không còn khớp mẫu.
   * </ul>
   */
  public static Map<String, Object> normalize(
      Map<String, Object> input, List<SpecField> fields, boolean strict) {
    Map<String, SpecField> byKey =
        fields.stream().collect(Collectors.toMap(SpecField::key, Function.identity(), (a, b) -> a));
    Map<String, Object> out = new LinkedHashMap<>();
    for (Map.Entry<String, Object> e : input.entrySet()) {
      String key = e.getKey();
      SpecField field = byKey.get(key);
      if (field == null) {
        if (strict) {
          throw ApiException.badRequest(
              fields.isEmpty()
                  ? "Danh mục này chưa có mẫu thông số, không thể nhập thông số"
                  : "Thông số \"" + key + "\" không có trong mẫu thông số của danh mục");
        }
        continue;
      }
      Object raw = e.getValue();
      if (raw == null || "".equals(raw)) continue;
      Object value = coerce(field, raw);
      if (value == null) {
        if (strict) throw ApiException.badRequest(describeInvalid(field));
        continue;
      }
      out.put(key, value);
    }
    if (strict) {
      List<String> missing =
          fields.stream().filter(f -> f.isRequired() && !out.containsKey(f.key())).map(SpecField::label).toList();
      if (!missing.isEmpty()) {
        throw ApiException.badRequest("Thiếu thông số bắt buộc: " + String.join(", ", missing));
      }
    }
    return out;
  }

  static Object coerce(SpecField field, Object raw) {
    switch (field.type()) {
      case "number": {
        Double n = null;
        if (raw instanceof Number num) n = num.doubleValue();
        else if (raw instanceof String s) n = parseDecimal(s.strip().replaceFirst(",", "."));
        return n != null && Double.isFinite(n) ? normalizeNumber(n) : null;
      }
      case "boolean":
        if (raw instanceof Boolean b) return b;
        if ("true".equals(raw)) return true;
        if ("false".equals(raw)) return false;
        return null;
      case "select": {
        if (!(raw instanceof String) && !(raw instanceof Number)) return null;
        String s = scalarToString(raw).strip().toLowerCase();
        // Trả về đúng cách viết trong mẫu để lọc chính xác (vd "8gb" -> "8GB")
        if (field.options() == null) return null;
        return field.options().stream().filter(o -> o.toLowerCase().equals(s)).findFirst().orElse(null);
      }
      case "text": {
        if (!(raw instanceof String) && !(raw instanceof Number)) return null;
        String s = SPACES.matcher(scalarToString(raw).strip()).replaceAll(" ");
        return !s.isEmpty() && s.length() <= MAX_TEXT_LENGTH ? s : null;
      }
      default:
        return null;
    }
  }

  static String describeInvalid(SpecField field) {
    return switch (field.type()) {
      case "number" -> "Thông số \"" + field.label() + "\" phải là số";
      case "boolean" -> "Thông số \"" + field.label() + "\" phải là có/không";
      case "select" ->
          "Thông số \"" + field.label() + "\" chỉ nhận: "
              + String.join(", ", field.options() == null ? List.of() : field.options());
      default ->
          "Thông số \"" + field.label() + "\" phải là chuỗi tối đa " + MAX_TEXT_LENGTH + " ký tự";
    };
  }

  /** Số nguyên giữ dạng Long (JSON {@code 8} thay vì {@code 8.0}), còn lại Double. */
  static Number normalizeNumber(double n) {
    if (n == Math.rint(n) && Math.abs(n) < 9.007199254740992E15) return (long) n;
    return n;
  }

  private static Double parseDecimal(String s) {
    if (!DECIMAL.matcher(s).matches()) return null;
    try {
      return Double.parseDouble(s);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static String scalarToString(Object raw) {
    if (raw instanceof Number n) return normalizeNumber(n.doubleValue()).toString();
    return raw.toString();
  }

  // ---------------------------------------------------------------- bộ lọc

  /** Một điều kiện lọc: khớp một trong các giá trị, hoặc khoảng số [min, max]. */
  public sealed interface SpecFilter permits ValuesFilter, RangeFilter {
    String key();
  }

  /** {@code values}: các JsonNode vô hướng (chuỗi / số / boolean). */
  public record ValuesFilter(String key, List<JsonNode> values) implements SpecFilter {
    /** JSON {@code {"key": value}} cho toán tử {@code @>}. */
    public List<String> containmentJson() {
      return values.stream()
          .map(v -> JSON.createObjectNode().set(key, v).toString())
          .toList();
    }
  }

  public record RangeFilter(String key, Double min, Double max) implements SpecFilter {}

  /** Đọc tham số {@code specs} (JSON) của API danh sách sản phẩm. */
  public static List<SpecFilter> parseFilter(String raw) {
    if (raw == null || raw.isBlank()) return List.of();
    JsonNode parsed;
    try {
      parsed = JSON.readTree(raw);
    } catch (JacksonException e) {
      throw ApiException.badRequest("Tham số specs phải là JSON hợp lệ");
    }
    if (parsed == null || !parsed.isObject()) {
      throw ApiException.badRequest("Tham số specs phải là một object JSON");
    }
    if (parsed.size() > 20) throw ApiException.badRequest("Tối đa 20 thông số lọc");

    List<SpecFilter> filters = new ArrayList<>();
    for (Map.Entry<String, JsonNode> e : parsed.properties()) {
      String key = e.getKey();
      JsonNode val = e.getValue();
      if (!SpecField.KEY_PATTERN.matcher(key).matches()) {
        throw ApiException.badRequest("Khóa thông số không hợp lệ: " + key);
      }
      if (isScalar(val)) {
        filters.add(new ValuesFilter(key, List.of(val)));
      } else if (val.isArray()) {
        List<JsonNode> values = new ArrayList<>();
        for (JsonNode v : val) {
          if (isScalar(v) && values.size() < 30) values.add(v);
        }
        if (!values.isEmpty()) filters.add(new ValuesFilter(key, values));
      } else if (val.isObject()) {
        Double min = rangeBound(val.get("min"), "min", key);
        Double max = rangeBound(val.get("max"), "max", key);
        if (min != null || max != null) filters.add(new RangeFilter(key, min, max));
      }
    }
    return filters;
  }

  private static boolean isScalar(JsonNode v) {
    return v != null && (v.isString() || v.isNumber() || v.isBoolean());
  }

  /** Giống {@code Number(x)} bên JS: null / thiếu / "" thì bỏ qua, không phải số thì 400. */
  private static Double rangeBound(JsonNode v, String name, String key) {
    if (v == null || v.isNull() || v.isMissingNode()) return null;
    Double n = null;
    if (v.isNumber()) n = v.doubleValue();
    else if (v.isBoolean()) n = v.booleanValue() ? 1.0 : 0.0;
    else if (v.isString()) {
      String s = v.stringValue();
      if (s.isEmpty()) return null;
      String t = s.strip();
      n = t.isEmpty() ? Double.valueOf(0) : parseDecimal(t);
    }
    if (n == null || !Double.isFinite(n)) {
      throw ApiException.badRequest("Giá trị " + name + " của " + key + " phải là số");
    }
    return n;
  }

  /** Biểu thức SQL lấy giá trị số của một thông số (null nếu không phải số). */
  public static String numericExpr(String alias, String keyParam) {
    return "(CASE WHEN jsonb_typeof(" + alias + ".specs -> :" + keyParam + ") = 'number' THEN ("
        + alias + ".specs ->> :" + keyParam + ")::numeric END)";
  }
}
