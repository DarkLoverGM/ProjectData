package vn.shopnova.category.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.category.CategoryDto;
import vn.shopnova.category.CategoryService;

/** API nội bộ (CONTRACTS.md §3) — cần header X-Internal-Token. Trả cả danh mục đã xóa mềm. */
@RestController
@RequestMapping("/internal/categories")
public class InternalCategoryController {

  private final CategoryService service;

  public InternalCategoryController(CategoryService service) {
    this.service = service;
  }

  public record IdsBody(@NotNull @Size(max = 1000) List<UUID> ids) {}

  @GetMapping("/{id}")
  public CategoryDto get(@PathVariable UUID id) {
    return service.internalGet(id);
  }

  @PostMapping("/batch")
  public List<CategoryDto> batch(@Valid @RequestBody IdsBody body) {
    return service.internalBatch(body.ids().stream().filter(Objects::nonNull).distinct().toList());
  }
}
