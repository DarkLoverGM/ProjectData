package vn.shopnova.brand;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import vn.shopnova.brand.common.HttpUrl;
import vn.shopnova.brand.common.OnCreate;

public class BrandBody {

  @NotNull(groups = OnCreate.class, message = "must be a string")
  @Size(min = 1, max = 120, message = "must be longer than or equal to 1 and shorter than or equal to 120 characters")
  public String name;

  @Size(min = 1, max = 150, message = "must be longer than or equal to 1 and shorter than or equal to 150 characters")
  public String slug;

  public Optional<@HttpUrl(requireTld = false) String> logoUrl;

  public Optional<String> description;

  public Optional<@HttpUrl String> website;

  public Boolean isActive;
}
