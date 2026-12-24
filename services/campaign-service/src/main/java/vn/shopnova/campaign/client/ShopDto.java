package vn.shopnova.campaign.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Gian hàng như shop-service trả ở {@code /internal/shops/**} (JSON giống entity Shop của NestJS). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ShopDto(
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
