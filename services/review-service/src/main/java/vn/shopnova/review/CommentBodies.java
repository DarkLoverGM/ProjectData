package vn.shopnova.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Optional;
import vn.shopnova.review.common.HttpUrl;
import vn.shopnova.review.common.Slugs;

public final class CommentBodies {
  private CommentBodies() {}

  public record CreateCommentBody(
      @NotNull(message = "must be a string")
          @Size(max = 3000, message = "must be shorter than or equal to 3000 characters")
          String content,
      @Min(value = 1, message = "must not be less than 1") @Max(value = 5, message = "must not be greater than 5")
          Integer rating,
      @Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID") String parentId,
      @Size(max = 5, message = "must contain no more than 5 elements")
          List<@NotNull @HttpUrl(message = "each value in images must be a URL address") String> images) {}

  /** rating: {@code null} = không gửi, {@code Optional.empty()} = gửi null (bỏ sao). */
  public record UpdateCommentBody(
      @Size(max = 3000, message = "must be shorter than or equal to 3000 characters") String content,
      Optional<
              @Min(value = 1, message = "must not be less than 1")
              @Max(value = 5, message = "must not be greater than 5")
              Integer>
          rating) {}
}
