package vn.shopnova.complaint;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.common.web.RateLimit;
import vn.shopnova.complaint.ComplaintDtos.CreateComplaintRequest;
import vn.shopnova.complaint.ComplaintDtos.ReplyComplaintRequest;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {

  private final ComplaintService service;

  public ComplaintController(ComplaintService service) {
    this.service = service;
  }

  @RateLimit(limit = 5, windowMs = 60_000)
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ComplaintView create(@CurrentUser AuthUser user, @Valid @RequestBody CreateComplaintRequest dto) {
    return service.create(UUID.fromString(user.id()), dto);
  }

  @GetMapping("/me")
  public Paginated<ComplaintView> mine(
      @CurrentUser AuthUser user,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) String status) {
    return service.findMine(UUID.fromString(user.id()), checkStatus(status), PageQuery.of(page, limit));
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping
  public Paginated<ComplaintView> all(
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) String status) {
    return service.findAll(checkStatus(status), PageQuery.of(page, limit));
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/reply")
  public ComplaintView reply(
      @CurrentUser AuthUser user,
      @PathVariable UUID id,
      @Valid @RequestBody ReplyComplaintRequest dto) {
    return service.reply(UUID.fromString(user.id()), id, dto);
  }

  /** Không truyền {@code status} = không lọc; giá trị khác 4 trạng thái (kể cả rỗng) → 400 như IsEnum. */
  static String checkStatus(String status) {
    if (status == null) return null;
    if (!ComplaintStatus.isValid(status)) {
      String msg = ComplaintStatus.invalidMessage("status");
      throw ApiException.withBody(
          HttpStatus.BAD_REQUEST, msg, ErrorBodies.of(HttpStatus.BAD_REQUEST, List.of(msg)));
    }
    return status;
  }
}
