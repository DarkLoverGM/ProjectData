package vn.shopnova.product.ref;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Danh mục nhận từ category-service ({@code /internal/categories/**}, kể cả đã xóa mềm). Lồng vào
 * {@code product.category} (chỉ khi chưa xóa mềm) và dùng {@code specFields} để kiểm tra specs.
 * Cache Redis {@code categorySummary}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CategorySummary(
    UUID id,
    Instant createdAt,
    Instant updatedAt,
    Instant deletedAt,
    String name,
    String slug,
    String description,
    String imageUrl,
    UUID parentId,
    boolean isActive,
    int sortOrder,
    List<SpecField> specFields) {

  public boolean deleted() {
    return deletedAt != null;
  }

  public List<SpecField> fields() {
    return specFields == null ? List.of() : specFields;
  }
}
