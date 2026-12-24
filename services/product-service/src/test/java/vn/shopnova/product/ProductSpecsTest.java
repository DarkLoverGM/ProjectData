package vn.shopnova.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.shopnova.product.ref.SpecField;
import vn.shopnova.common.error.ApiException;

class ProductSpecsTest {

  private static final List<SpecField> FIELDS =
      List.of(
          new SpecField("ram", "RAM", "select", null, List.of("8GB", "16GB"), true, true),
          new SpecField("screenSize", "Màn hình", "number", "inch", null, true, false),
          new SpecField("anc", "Chống ồn", "boolean", null, null, true, false),
          new SpecField("chip", "Chip", "text", null, null, false, false));

  private static Map<String, Object> map(Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
    return m;
  }

  @Test
  void normalizesValues() {
    Map<String, Object> out =
        ProductSpecs.normalize(
            map("ram", " 16gb ", "screenSize", "6,7", "anc", "true", "chip", "  Apple   M3  "), FIELDS, true);
    assertThat(out).containsExactly(
        Map.entry("ram", "16GB"), Map.entry("screenSize", 6.7), Map.entry("anc", true), Map.entry("chip", "Apple M3"));
  }

  @Test
  void integralNumbersStayIntegers() {
    Map<String, Object> out = ProductSpecs.normalize(map("ram", "8GB", "screenSize", 15.0), FIELDS, true);
    assertThat(out.get("screenSize")).isEqualTo(15L);
  }

  @Test
  void strictRejectsUnknownKeyWrongTypeAndMissingRequired() {
    assertThatThrownBy(() -> ProductSpecs.normalize(map("ram", "8GB", "color", "red"), FIELDS, true))
        .isInstanceOf(ApiException.class)
        .hasMessage("Thông số \"color\" không có trong mẫu thông số của danh mục");
    assertThatThrownBy(() -> ProductSpecs.normalize(map("ram", "8GB", "screenSize", "abc"), FIELDS, true))
        .hasMessage("Thông số \"Màn hình\" phải là số");
    assertThatThrownBy(() -> ProductSpecs.normalize(map("ram", "32GB"), FIELDS, true))
        .hasMessage("Thông số \"RAM\" chỉ nhận: 8GB, 16GB");
    assertThatThrownBy(() -> ProductSpecs.normalize(map("anc", "yes"), FIELDS, true))
        .hasMessage("Thông số \"Chống ồn\" phải là có/không");
    assertThatThrownBy(() -> ProductSpecs.normalize(map("screenSize", 6), FIELDS, true))
        .hasMessage("Thiếu thông số bắt buộc: RAM");
    assertThatThrownBy(() -> ProductSpecs.normalize(map("x", 1), List.of(), true))
        .hasMessage("Danh mục này chưa có mẫu thông số, không thể nhập thông số");
  }

  @Test
  void lenientModeDropsInvalidValues() {
    Map<String, Object> out =
        ProductSpecs.normalize(map("ram", "32GB", "color", "red", "chip", "M3", "screenSize", ""), FIELDS, false);
    assertThat(out).containsExactly(Map.entry("chip", "M3"));
  }

  @Test
  void textLongerThan200IsInvalid() {
    assertThatThrownBy(() -> ProductSpecs.normalize(map("ram", "8GB", "chip", "x".repeat(201)), FIELDS, true))
        .hasMessage("Thông số \"Chip\" phải là chuỗi tối đa 200 ký tự");
  }

  @Test
  void parsesFilter() {
    List<ProductSpecs.SpecFilter> filters =
        ProductSpecs.parseFilter("{\"ram\":[\"8GB\",\"16GB\",{\"x\":1}],\"screenSize\":{\"min\":6,\"max\":\"7.5\"},\"anc\":true,\"empty\":[],\"noRange\":{}}");
    assertThat(filters).hasSize(3);
    ProductSpecs.ValuesFilter ram = (ProductSpecs.ValuesFilter) filters.get(0);
    assertThat(ram.containmentJson()).containsExactly("{\"ram\":\"8GB\"}", "{\"ram\":\"16GB\"}");
    assertThat(filters.get(1)).isEqualTo(new ProductSpecs.RangeFilter("screenSize", 6.0, 7.5));
    assertThat(((ProductSpecs.ValuesFilter) filters.get(2)).containmentJson()).containsExactly("{\"anc\":true}");
  }

  @Test
  void blankFilterIsEmpty() {
    assertThat(ProductSpecs.parseFilter(null)).isEmpty();
    assertThat(ProductSpecs.parseFilter("  ")).isEmpty();
  }

  @Test
  void rejectsInvalidFilters() {
    assertThatThrownBy(() -> ProductSpecs.parseFilter("{bad")).hasMessage("Tham số specs phải là JSON hợp lệ");
    assertThatThrownBy(() -> ProductSpecs.parseFilter("[1]")).hasMessage("Tham số specs phải là một object JSON");
    assertThatThrownBy(() -> ProductSpecs.parseFilter("{\"1x\":1}")).hasMessage("Khóa thông số không hợp lệ: 1x");
    assertThatThrownBy(() -> ProductSpecs.parseFilter("{\"size\":{\"min\":\"abc\"}}"))
        .hasMessage("Giá trị min của size phải là số");
    StringBuilder many = new StringBuilder("{");
    for (int i = 0; i < 21; i++) many.append(i == 0 ? "" : ",").append("\"k").append(i).append("\":1");
    assertThatThrownBy(() -> ProductSpecs.parseFilter(many.append("}").toString())).hasMessage("Tối đa 20 thông số lọc");
  }

  @Test
  void arrayValuesCappedAt30() {
    StringBuilder arr = new StringBuilder("{\"chip\":[");
    for (int i = 0; i < 40; i++) arr.append(i == 0 ? "" : ",").append(i);
    ProductSpecs.ValuesFilter f = (ProductSpecs.ValuesFilter) ProductSpecs.parseFilter(arr.append("]}").toString()).get(0);
    assertThat(f.values()).hasSize(30);
  }

  @Test
  void numericExprUsesTypeGuard() {
    assertThat(ProductSpecs.numericExpr("p", "k"))
        .isEqualTo("(CASE WHEN jsonb_typeof(p.specs -> :k) = 'number' THEN (p.specs ->> :k)::numeric END)");
  }
}
