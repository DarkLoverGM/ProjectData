package vn.shopnova.product.ref;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.UUID;

/** Thương hiệu nhận từ brand-service (kể cả đã xóa mềm) — lồng vào {@code product.brand}. Cache {@code brandSummary}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BrandSummary(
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

  public boolean deleted() {
    return deletedAt != null;
  }
}
