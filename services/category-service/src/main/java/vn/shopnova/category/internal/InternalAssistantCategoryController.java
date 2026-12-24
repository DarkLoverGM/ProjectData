package vn.shopnova.category.internal;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.category.CategoryRepository;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — category / assistant): danh sách gọn mọi danh mục
 * chưa xóa mềm (kể cả đang tắt), sắp theo tên. Assistant dùng để dựng cây danh mục cho công cụ
 * {@code list_categories_and_brands}, lọc theo danh mục con và dò tên danh mục khớp từ khóa tìm kiếm.
 */
@RestController
@RequestMapping("/internal/assistant/categories")
public class InternalAssistantCategoryController {

  public record CategoryBrief(UUID id, String name, UUID parentId) {}

  private final CategoryRepository categories;

  public InternalAssistantCategoryController(CategoryRepository categories) {
    this.categories = categories;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public List<CategoryBrief> list() {
    return categories.findByDeletedAtIsNull(Sort.by("name")).stream()
        .map(c -> new CategoryBrief(c.id, c.name, c.parentId))
        .toList();
  }
}
