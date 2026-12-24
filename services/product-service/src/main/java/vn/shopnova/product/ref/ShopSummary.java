package vn.shopnova.product.ref;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Gian hàng nhận từ shop-service ({@code ShopDto}, không kèm owner) — lồng vào {@code product.shop}
 * và dựng các trường {@code shop*} của ProductSnapshot. Cache {@code shopSummary}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ShopSummary(
    UUID id,
    Instant createdAt,
    Instant updatedAt,
    UUID ownerId,
    String name,
    String slug,
    String logoUrl,
    String description,
    String businessLicenseUrl,
    String status,
    int penaltyPoints,
    BigDecimal escrowBalance,
    BigDecimal availableBalance,
    double ratingAvg) {

  public static final String APPROVED = "approved";
}
