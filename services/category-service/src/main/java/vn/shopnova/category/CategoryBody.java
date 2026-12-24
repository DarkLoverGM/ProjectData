package vn.shopnova.category;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Optional;
import vn.shopnova.category.common.HttpUrl;
import vn.shopnova.category.common.OnCreate;
import vn.shopnova.category.common.Slugs;

/** Body tạo (POST, nhóm OnCreate) và sửa (PATCH) danh mục. */
public class CategoryBody {

  @NotNull(groups = OnCreate.class, message = "must be a string")
  @Size(min = 1, max = 120, message = "must be longer than or equal to 1 and shorter than or equal to 120 characters")
  public String name;

  @Size(min = 1, max = 150, message = "must be longer than or equal to 1 and shorter than or equal to 150 characters")
  public String slug;

  public Optional<String> description;

  public Optional<@HttpUrl(requireTld = false) String> imageUrl;

  public Optional<@Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID") String> parentId;

  public Boolean isActive;

  @Min(value = 0, message = "must not be less than 0")
  public Integer sortOrder;

  @Size(max = 40, message = "must contain no more than 40 elements")
  public List<@NotNull @Valid SpecFieldDto> specFields;

  public static class SpecFieldDto {
    @NotNull(message = "chỉ gồm chữ cái, số, dấu _ (bắt đầu bằng chữ cái, tối đa 40 ký tự)")
    @Pattern(
        regexp = SpecField.KEY_REGEX,
        message = "chỉ gồm chữ cái, số, dấu _ (bắt đầu bằng chữ cái, tối đa 40 ký tự)")
    public String key;

    @NotNull(message = "must be a string")
    @Size(min = 1, max = 60, message = "must be longer than or equal to 1 and shorter than or equal to 60 characters")
    public String label;

    @NotNull(message = "must be one of the following values: text, number, select, boolean")
    @Pattern(
        regexp = "text|number|select|boolean",
        message = "must be one of the following values: text, number, select, boolean")
    public String type;

    @Size(max = 20, message = "must be shorter than or equal to 20 characters")
    public String unit;

    @Size(max = 50, message = "must contain no more than 50 elements")
    public List<
            @NotNull
            @Size(min = 1, max = 60, message = "each value must be longer than or equal to 1 and shorter than or equal to 60 characters")
            String>
        options;

    public Boolean filterable;
    public Boolean required;
  }
}
