package vn.shopnova.product;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.product.common.Errors;
import vn.shopnova.product.common.OnCreate;
import vn.shopnova.product.common.Slugs;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.web.Paginated;

@RestController
@RequestMapping("/api/products")
public class ProductController {

  private final ProductService service;
  private final ProductSearch search;

  public ProductController(ProductService service, ProductSearch search) {
    this.service = service;
    this.search = search;
  }

  @Public
  @GetMapping
  public Paginated<Product> findAll(@Valid @ModelAttribute ProductQuery query) {
    return search.findAll(query);
  }

  /** Giá trị thông số trong một danh mục, dùng để dựng bộ lọc. */
  @Public
  @GetMapping("/spec-facets")
  public Map<String, Object> specFacets(@RequestParam(required = false) String categoryId) {
    if (!Slugs.isUuid(categoryId)) throw Errors.validation("categoryId must be a UUID");
    return search.specFacets(UUID.fromString(categoryId));
  }

  @Roles({Roles.SELLER, Roles.ADMIN})
  @GetMapping("/seller/mine")
  public List<Product> myShopProducts(@CurrentUser AuthUser user) {
    return service.findMyShopProducts(UUID.fromString(user.id()));
  }

  @Roles({Roles.SELLER, Roles.ADMIN})
  @PostMapping("/seller")
  @ResponseStatus(HttpStatus.CREATED)
  public Product createForSeller(
      @CurrentUser AuthUser user, @Validated(OnCreate.class) @RequestBody ProductBody dto) {
    return service.createForSeller(UUID.fromString(user.id()), dto);
  }

  @Roles({Roles.SELLER, Roles.ADMIN})
  @PatchMapping("/seller/{id}")
  public Product updateForSeller(
      @CurrentUser AuthUser user, @PathVariable UUID id, @Valid @RequestBody ProductBody dto) {
    return service.updateForSeller(UUID.fromString(user.id()), id, dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/approve")
  public Product approve(
      @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
    Object status = body == null ? null : body.get("status");
    return service.approve(id, status == null ? null : status.toString());
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/trash")
  public List<Product> findTrash() {
    return service.findTrash();
  }

  @Public
  @GetMapping("/{idOrSlug}")
  public Product findOne(@PathVariable String idOrSlug) {
    return service.findOne(idOrSlug);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Product create(@Validated(OnCreate.class) @RequestBody ProductBody dto) {
    return service.create(dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}")
  public Product update(@PathVariable UUID id, @Valid @RequestBody ProductBody dto) {
    return service.update(id, dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @DeleteMapping("/{id}")
  public Map<String, Object> remove(@PathVariable UUID id) {
    return service.remove(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/restore")
  public Product restore(@PathVariable UUID id) {
    return service.restore(id);
  }

  @Roles(Roles.ADMIN)
  @DeleteMapping("/{id}/permanent")
  public Map<String, Object> forceRemove(@PathVariable UUID id) {
    return service.forceRemove(id);
  }
}
