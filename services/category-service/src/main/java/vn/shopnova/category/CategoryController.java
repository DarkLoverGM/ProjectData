package vn.shopnova.category;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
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
import vn.shopnova.category.common.OnCreate;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.auth.Roles;

/**
 * Route public danh mục. Cache danh sách bị xóa ở tầng controller ({@code @CacheEvict} chạy sau khi
 * method service — và transaction của nó — đã commit), tránh nạp lại dữ liệu cũ vào cache.
 */
@RestController
@RequestMapping("/api/categories")
public class CategoryController {

  private final CategoryService service;

  public CategoryController(CategoryService service) {
    this.service = service;
  }

  @Public
  @GetMapping
  public List<CategoryTreeDto> findAll(@RequestParam(required = false) String active) {
    return service.findAll("true".equals(active));
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/trash")
  public List<CategoryDto> findTrash() {
    return service.findTrash();
  }

  @Public
  @GetMapping("/{idOrSlug}")
  public CategoryTreeDto findOne(@PathVariable String idOrSlug) {
    return service.findOne(idOrSlug);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping
  @CacheEvict(cacheNames = CategoryService.LIST_CACHE, allEntries = true)
  @ResponseStatus(HttpStatus.CREATED)
  public CategoryDto create(@Validated(OnCreate.class) @RequestBody CategoryBody dto) {
    return service.create(dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}")
  @CacheEvict(cacheNames = CategoryService.LIST_CACHE, allEntries = true)
  public CategoryTreeDto update(@PathVariable UUID id, @Valid @RequestBody CategoryBody dto) {
    return service.update(id, dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @DeleteMapping("/{id}")
  @CacheEvict(cacheNames = CategoryService.LIST_CACHE, allEntries = true)
  public Map<String, Object> remove(@PathVariable UUID id) {
    return service.remove(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}/restore")
  @CacheEvict(cacheNames = CategoryService.LIST_CACHE, allEntries = true)
  public CategoryTreeDto restore(@PathVariable UUID id) {
    return service.restore(id);
  }

  @Roles(Roles.ADMIN)
  @DeleteMapping("/{id}/permanent")
  @CacheEvict(cacheNames = CategoryService.LIST_CACHE, allEntries = true)
  public Map<String, Object> forceRemove(@PathVariable UUID id) {
    return service.forceRemove(id);
  }
}
