package vn.shopnova.brand.internal;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.brand.BrandRepository;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — brand / assistant): danh sách gọn mọi thương hiệu
 * chưa xóa mềm (kể cả đang tắt), sắp theo tên — cho công cụ {@code list_categories_and_brands} và dò tên
 * thương hiệu khớp từ khóa tìm kiếm.
 */
@RestController
@RequestMapping("/internal/assistant/brands")
public class InternalAssistantBrandController {

  public record BrandBrief(UUID id, String name) {}

  private final BrandRepository brands;

  public InternalAssistantBrandController(BrandRepository brands) {
    this.brands = brands;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public List<BrandBrief> list() {
    return brands.findByDeletedAtIsNull(Sort.by("name")).stream().map(b -> new BrandBrief(b.id, b.name)).toList();
  }
}
