package vn.shopnova.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import vn.shopnova.product.common.HttpUrl;
import vn.shopnova.product.common.OnCreate;
import vn.shopnova.product.common.Slugs;

/** Body tạo (POST, nhóm OnCreate) và sửa (PATCH) sản phẩm. */
public class ProductBody {

  @NotNull(groups = OnCreate.class, message = "must be a string")
  @Size(min = 1, max = 200, message = "must be longer than or equal to 1 and shorter than or equal to 200 characters")
  public String name;

  @Size(min = 1, max = 220, message = "must be longer than or equal to 1 and shorter than or equal to 220 characters")
  public String slug;

  @Size(min = 1, max = 80, message = "must be longer than or equal to 1 and shorter than or equal to 80 characters")
  public String sku;

  public String description;

  @NotNull(groups = OnCreate.class, message = "must be a number conforming to the specified constraints")
  @DecimalMin(value = "0", message = "must not be less than 0")
  public BigDecimal price;

  public Optional<@DecimalMin(value = "0", message = "must not be less than 0") BigDecimal> salePrice;

  @Min(value = 0, message = "must not be less than 0")
  public Integer stock;

  public Optional<@HttpUrl(requireTld = false) String> thumbnailUrl;

  @Size(max = 10, message = "must contain no more than 10 elements")
  public List<@NotNull @HttpUrl(requireTld = false, message = "each value in images must be a URL address") String> images;

  public Optional<@Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID") String> categoryId;

  public Optional<@Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID") String> brandId;

  public Boolean isActive;

  public Boolean isFeatured;

  /** Thông số {key: giá trị} theo mẫu specFields của danh mục (server kiểm tra + chuẩn hóa). */
  public Map<String, Object> specs;
}
