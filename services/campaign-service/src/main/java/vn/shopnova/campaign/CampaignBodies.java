package vn.shopnova.campaign;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import vn.shopnova.campaign.common.HttpUrl;
import vn.shopnova.campaign.common.Slugs;

public final class CampaignBodies {
  private CampaignBodies() {}

  public record CreateCampaignBody(
      @NotNull(message = "must be a string")
          @Size(min = 3, max = 160, message = "must be longer than or equal to 3 and shorter than or equal to 160 characters")
          String name,
      @HttpUrl(requireTld = false) String bannerUrl,
      String description,
      @NotNull(message = "must be a valid ISO 8601 date string") String startDate,
      @NotNull(message = "must be a valid ISO 8601 date string") String endDate,
      @Min(value = 0, message = "must not be less than 0") @Max(value = 90, message = "must not be greater than 90")
          Integer minDiscountPercent,
      @Min(value = 1, message = "must not be less than 1") Integer maxSlots,
      Boolean isActive) {}

  /** Sửa sự kiện (PATCH): trường nào null thì giữ nguyên; slug không đổi để không gãy link cũ. */
  public record UpdateCampaignBody(
      @Size(min = 3, max = 160, message = "must be longer than or equal to 3 and shorter than or equal to 160 characters")
          String name,
      @HttpUrl(requireTld = false) String bannerUrl,
      String description,
      String startDate,
      String endDate,
      @Min(value = 0, message = "must not be less than 0") @Max(value = 90, message = "must not be greater than 90")
          Integer minDiscountPercent,
      @Min(value = 1, message = "must not be less than 1") Integer maxSlots,
      Boolean isActive) {}

  public record RegisterCampaignProductBody(
      @NotNull(message = "must be a UUID") @Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID")
          String productId,
      @NotNull(message = "must be a number conforming to the specified constraints")
          @DecimalMin(value = "0", message = "must not be less than 0")
          BigDecimal campaignPrice) {}

  public record ReviewCampaignProductBody(
      @NotNull(message = "must be one of the following values: pending, approved, rejected")
          @Pattern(
              regexp = "pending|approved|rejected",
              message = "must be one of the following values: pending, approved, rejected")
          String status) {}
}
