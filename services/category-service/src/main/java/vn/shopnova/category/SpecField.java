package vn.shopnova.category;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Một trường trong mẫu thông số kỹ thuật của danh mục (lưu trong {@code category.specFields}).
 * Sản phẩm thuộc danh mục lưu giá trị vào {@code products.specs}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SpecField(
    String key,
    String label,
    String type,
    String unit,
    List<String> options,
    Boolean filterable,
    Boolean required) {

  public static final List<String> TYPES = List.of("text", "number", "select", "boolean");
  public static final String KEY_REGEX = "^[a-zA-Z][a-zA-Z0-9_]{0,39}$";
  public static final Pattern KEY_PATTERN = Pattern.compile(KEY_REGEX);

  public boolean isFilterable() {
    return Boolean.TRUE.equals(filterable);
  }

  public boolean isRequired() {
    return Boolean.TRUE.equals(required);
  }
}
