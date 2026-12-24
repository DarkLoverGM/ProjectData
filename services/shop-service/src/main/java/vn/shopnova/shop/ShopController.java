package vn.shopnova.shop;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.shop.common.OnCreate;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;

@RestController
@RequestMapping("/api/shops")
public class ShopController {

  private final ShopService service;

  public ShopController(ShopService service) {
    this.service = service;
  }

  @Public
  @GetMapping
  public List<Shop> findAll(@RequestParam(required = false) String all) {
    return service.findAll(!"true".equals(all));
  }

  @GetMapping("/me")
  public Shop myShop(@CurrentUser AuthUser user) {
    return service.findByOwner(UUID.fromString(user.id()));
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public Shop register(
      @CurrentUser AuthUser user, @Validated(OnCreate.class) @RequestBody ShopBodies.ShopBody dto) {
    return service.register(UUID.fromString(user.id()), dto);
  }

  @PatchMapping("/me")
  public Shop updateMine(@CurrentUser AuthUser user, @Valid @RequestBody ShopBodies.ShopBody dto) {
    return service.updateMine(UUID.fromString(user.id()), dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/review")
  public Shop review(@PathVariable UUID id, @Valid @RequestBody ShopBodies.ReviewShopBody dto) {
    return service.review(id, dto);
  }

  @Public
  @GetMapping("/{idOrSlug}")
  public Shop findOne(@PathVariable String idOrSlug) {
    return service.findOne(idOrSlug);
  }
}
