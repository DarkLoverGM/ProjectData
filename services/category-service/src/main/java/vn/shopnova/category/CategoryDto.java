package vn.shopnova.category;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mọi cột của danh mục (không quan hệ) — JSON giống entity TypeORM. Dùng cho trash, create, quan hệ
 * {@code parent}/{@code children} và API nội bộ {@code /internal/categories/**} (kể cả đã xóa mềm).
 * Là record nên cache Redis (Jackson) đọc lại được.
 */
public record CategoryDto(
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

  public static CategoryDto of(Category c) {
    return new CategoryDto(
        c.id, c.createdAt, c.updatedAt, c.deletedAt, c.name, c.slug, c.description, c.imageUrl,
        c.parentId, c.isActive, c.sortOrder,
        c.specFields == null ? new ArrayList<>() : new ArrayList<>(c.specFields));
  }
}
