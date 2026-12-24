package vn.shopnova.brand;

import java.time.Instant;
import java.util.UUID;

/**
 * JSON của thương hiệu (mọi cột, như entity TypeORM). Dùng cho API public và nội bộ
 * {@code /internal/brands/**} (kể cả đã xóa mềm). Là record nên cache Redis (Jackson) đọc lại được.
 */
public record BrandDto(
    UUID id,
    Instant createdAt,
    Instant updatedAt,
    Instant deletedAt,
    String name,
    String slug,
    String logoUrl,
    String description,
    String website,
    boolean isActive) {

  public static BrandDto of(Brand b) {
    return new BrandDto(
        b.id, b.createdAt, b.updatedAt, b.deletedAt, b.name, b.slug, b.logoUrl, b.description,
        b.website, b.isActive);
  }
}
