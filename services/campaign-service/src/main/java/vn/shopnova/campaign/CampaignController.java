package vn.shopnova.campaign;

import jakarta.validation.Valid;
import java.util.List;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;

@RestController
@RequestMapping("/api/campaigns")
public class CampaignController {

  private final CampaignService service;

  public CampaignController(CampaignService service) {
    this.service = service;
  }

  @Public
  @GetMapping("/active")
  public List<Campaign> active() {
    return service.findActive();
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/trash")
  public List<Campaign> findTrash() {
    return service.findTrash();
  }

  @Roles({Roles.ADMIN, Roles.STAFF, Roles.SELLER})
  @GetMapping
  public List<Campaign> findAll() {
    return service.findAll();
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Campaign create(@Valid @RequestBody CampaignBodies.CreateCampaignBody dto) {
    return service.create(dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF, Roles.SELLER})
  @GetMapping("/{id}")
  public Campaign findOne(@PathVariable UUID id) {
    return service.findOne(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}")
  public Campaign update(
      @PathVariable UUID id, @Valid @RequestBody CampaignBodies.UpdateCampaignBody dto) {
    return service.update(id, dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @DeleteMapping("/{id}")
  public Map<String, Object> remove(@PathVariable UUID id) {
    return service.remove(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/restore")
  public Campaign restore(@PathVariable UUID id) {
    return service.restore(id);
  }

  @Roles(Roles.ADMIN)
  @DeleteMapping("/{id}/permanent")
  public Map<String, Object> forceRemove(@PathVariable UUID id) {
    return service.forceRemove(id);
  }

  @Roles({Roles.SELLER, Roles.ADMIN})
  @PostMapping("/{id}/register")
  @ResponseStatus(HttpStatus.CREATED)
  public CampaignProduct registerProduct(
      @CurrentUser AuthUser user,
      @PathVariable UUID id,
      @Valid @RequestBody CampaignBodies.RegisterCampaignProductBody dto) {
    return service.registerProduct(UUID.fromString(user.id()), id, dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/registrations/{id}/review")
  public CampaignProduct reviewRegistration(
      @PathVariable UUID id, @Valid @RequestBody CampaignBodies.ReviewCampaignProductBody dto) {
    return service.reviewRegistration(id, dto);
  }
}
