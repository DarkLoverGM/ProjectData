package vn.shopnova.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.shopnova.common.error.ApiException;

class SpecFieldNormalizerTest {

  private static CategoryBody.SpecFieldDto field(String key, String label, String type, List<String> options) {
    CategoryBody.SpecFieldDto f = new CategoryBody.SpecFieldDto();
    f.key = key;
    f.label = label;
    f.type = type;
    f.options = options;
    return f;
  }

  @Test
  void trimsLabelsDedupesOptionsAndDefaultsFlags() {
    CategoryBody.SpecFieldDto ram = field("ram", "  RAM ", "select", List.of(" 8GB", "8GB", "", "16GB "));
    ram.unit = "   ";
    ram.filterable = true;
    CategoryBody.SpecFieldDto screen = field("screenSize", "Màn hình", "number", List.of("ignored"));
    screen.unit = " inch ";

    List<SpecField> out = SpecFieldNormalizer.normalize(List.of(ram, screen));

    assertThat(out.get(0)).isEqualTo(new SpecField("ram", "RAM", "select", null, List.of("8GB", "16GB"), true, false));
    // options chỉ giữ cho kiểu select
    assertThat(out.get(1)).isEqualTo(new SpecField("screenSize", "Màn hình", "number", "inch", null, false, false));
  }

  @Test
  void rejectsDuplicateKeys() {
    assertThatThrownBy(
            () -> SpecFieldNormalizer.normalize(
                List.of(field("ram", "RAM", "text", null), field("ram", "RAM 2", "text", null))))
        .isInstanceOf(ApiException.class)
        .hasMessage("Trùng khóa thông số: ram");
  }

  @Test
  void selectNeedsAtLeastOneOption() {
    assertThatThrownBy(() -> SpecFieldNormalizer.normalize(List.of(field("os", "Hệ điều hành", "select", List.of(" ")))))
        .isInstanceOf(ApiException.class)
        .hasMessage("Thông số \"Hệ điều hành\" kiểu lựa chọn cần ít nhất 1 giá trị");
  }

  @Test
  void keyPattern() {
    assertThat(SpecField.KEY_PATTERN.matcher("screenSize_2").matches()).isTrue();
    assertThat(SpecField.KEY_PATTERN.matcher("2ram").matches()).isFalse();
    assertThat(SpecField.KEY_PATTERN.matcher("a".repeat(41)).matches()).isFalse();
  }
}
