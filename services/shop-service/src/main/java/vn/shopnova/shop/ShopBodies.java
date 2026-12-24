package vn.shopnova.shop;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import vn.shopnova.shop.common.HttpUrl;
import vn.shopnova.shop.common.OnCreate;

public final class ShopBodies {
  private ShopBodies() {}

  /** Đăng ký (POST, nhóm OnCreate) / sửa gian hàng của mình (PATCH). */
  public static class ShopBody {
    @NotNull(groups = OnCreate.class, message = "must be a string")
    @Size(min = 2, max = 120, message = "must be longer than or equal to 2 and shorter than or equal to 120 characters")
    public String name;

    public Optional<String> description;

    public Optional<@HttpUrl(requireTld = false) String> logoUrl;

    public Optional<@HttpUrl(requireTld = false) String> businessLicenseUrl;
  }

  public record ReviewShopBody(
      @NotNull(message = "must be one of the following values: pending, approved, suspended")
          @Pattern(
              regexp = "pending|approved|suspended",
              message = "must be one of the following values: pending, approved, suspended")
          String status,
      @Min(value = 0, message = "must not be less than 0") Integer addPenaltyPoints) {}
}
