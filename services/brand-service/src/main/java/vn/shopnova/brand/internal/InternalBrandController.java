package vn.shopnova.brand.internal;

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
import vn.shopnova.brand.BrandDto;
import vn.shopnova.brand.BrandService;

/** API nội bộ (CONTRACTS.md §3) — cần header X-Internal-Token. Trả cả thương hiệu đã xóa mềm. */
@RestController
@RequestMapping("/internal/brands")
public class InternalBrandController {

  private final BrandService service;

  public InternalBrandController(BrandService service) {
    this.service = service;
  }

  public record IdsBody(@NotNull @Size(max = 1000) List<UUID> ids) {}

  @GetMapping("/{id}")
  public BrandDto get(@PathVariable UUID id) {
    return service.internalGet(id);
  }

  @PostMapping("/batch")
  public List<BrandDto> batch(@Valid @RequestBody IdsBody body) {
    return service.internalBatch(body.ids().stream().filter(Objects::nonNull).distinct().toList());
  }
}
