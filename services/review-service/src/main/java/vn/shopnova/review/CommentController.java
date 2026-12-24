package vn.shopnova.review;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.common.web.RateLimit;

@RestController
@RequestMapping("/api")
public class CommentController {

  private final CommentService service;

  public CommentController(CommentService service) {
    this.service = service;
  }

  @Public
  @GetMapping("/products/{productId}/comments")
  public Paginated<Comment> list(
      @PathVariable UUID productId,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer limit) {
    return service.listByProduct(productId, PageQuery.of(page, limit));
  }

  @RateLimit(limit = 10, windowMs = 60_000)
  @PostMapping("/products/{productId}/comments")
  @ResponseStatus(HttpStatus.CREATED)
  public Comment create(
      @CurrentUser AuthUser user,
      @PathVariable UUID productId,
      @Valid @RequestBody CommentBodies.CreateCommentBody dto) {
    return service.create(UUID.fromString(user.id()), productId, dto);
  }

  @PatchMapping("/comments/{id}")
  public Comment update(
      @CurrentUser AuthUser user,
      @PathVariable UUID id,
      @Valid @RequestBody CommentBodies.UpdateCommentBody dto) {
    return service.update(user, id, dto);
  }

  @DeleteMapping("/comments/{id}")
  public Map<String, Object> remove(@CurrentUser AuthUser user, @PathVariable UUID id) {
    return service.remove(user, id);
  }
}
