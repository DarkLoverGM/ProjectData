package vn.shopnova.category;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import vn.shopnova.common.error.ApiException;

/** Chuẩn hóa mẫu thông số: bỏ khoảng trắng, loại option trùng, kiểm tra key trùng. */
public final class SpecFieldNormalizer {
  private SpecFieldNormalizer() {}

  public static List<SpecField> normalize(List<CategoryBody.SpecFieldDto> fields) {
    if (fields == null) return new ArrayList<>();
    Set<String> seen = new HashSet<>();
    List<SpecField> out = new ArrayList<>();
    for (CategoryBody.SpecFieldDto f : fields) {
      if (!seen.add(f.key)) {
        throw ApiException.badRequest("Trùng khóa thông số: " + f.key);
      }
      List<String> options = null;
      if ("select".equals(f.type)) {
        LinkedHashSet<String> uniq = new LinkedHashSet<>();
        if (f.options != null) {
          for (String o : f.options) {
            String t = o == null ? "" : o.trim();
            if (!t.isEmpty()) uniq.add(t);
          }
        }
        if (uniq.isEmpty()) {
          throw ApiException.badRequest(
              "Thông số \"" + f.label + "\" kiểu lựa chọn cần ít nhất 1 giá trị");
        }
        options = new ArrayList<>(uniq);
      }
      String unit = f.unit == null || f.unit.trim().isEmpty() ? null : f.unit.trim();
      out.add(
          new SpecField(
              f.key,
              f.label.trim(),
              f.type,
              unit,
              options,
              Boolean.TRUE.equals(f.filterable),
              Boolean.TRUE.equals(f.required)));
    }
    return out;
  }
}
