package vn.shopnova.category;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Danh mục kèm quan hệ {@code parent} (null nếu không có) và {@code children} — như TypeORM relations. */
public record CategoryTreeDto(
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
    List<SpecField> specFields,
    CategoryDto parent,
    List<CategoryDto> children) {

  public static CategoryTreeDto of(Category c, CategoryDto parent, List<CategoryDto> children) {
    CategoryDto d = CategoryDto.of(c);
    return new CategoryTreeDto(
        d.id(), d.createdAt(), d.updatedAt(), d.deletedAt(), d.name(), d.slug(), d.description(),
        d.imageUrl(), d.parentId(), d.isActive(), d.sortOrder(), d.specFields(), parent, children);
  }
}
