package vn.shopnova.product.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — product / assistant). Chỉ đọc bảng {@code products};
 * assistant tự ghép tên danh mục / thương hiệu / shop, đánh giá, sự kiện từ service sở hữu.
 */
@RestController
@RequestMapping("/internal/assistant/products")
public class InternalAssistantProductController {

  private static final Pattern UUID_RE =
      Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", Pattern.CASE_INSENSITIVE);

  private final NamedParameterJdbcTemplate jdbc;

  public InternalAssistantProductController(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Sản phẩm đang bán (chưa xóa mềm + isActive + approved) xếp theo độ liên quan: {total, items}. */
  @PostMapping("/search")
  @ResponseStatus(HttpStatus.OK)
  @Transactional(readOnly = true)
  public AssistantSearchQuery.Result search(@Valid @RequestBody AssistantSearchQuery query) {
    AssistantSearchQuery.Sql sql = query.toSql();
    MapSqlParameterSource params = sql.params();
    params.addValue("limit", sql.limit());
    String base = " FROM products p WHERE " + AssistantSearchQuery.VISIBLE + sql.where();
    List<AssistantProductRow> items =
        jdbc.query(
            "SELECT " + AssistantProductRow.COLUMNS + base + " ORDER BY " + sql.orderBy() + " LIMIT :limit",
            params,
            AssistantProductRow::map);
    Long total = jdbc.queryForObject("SELECT COUNT(*)" + base, params, Long.class);
    return new AssistantSearchQuery.Result(total == null ? 0 : total, items);
  }

  public record ResolveBody(@NotNull @Size(max = 500) List<String> keys) {}

  /**
   * Sản phẩm chưa xóa mềm (kể cả đang ẩn) theo id hoặc slug — cho chi tiết, đánh giá, tính tiền, đề xuất
   * thao tác, sản phẩm trong sự kiện. Thứ tự không đảm bảo; bên gọi tự kiểm tra isActive / approvalStatus.
   */
  @PostMapping("/resolve")
  @ResponseStatus(HttpStatus.OK)
  @Transactional(readOnly = true)
  public List<AssistantProductRow> resolve(@Valid @RequestBody ResolveBody body) {
    List<UUID> ids = new ArrayList<>();
    List<String> slugs = new ArrayList<>();
    for (String k : body.keys()) {
      if (k == null || k.isBlank()) continue;
      if (UUID_RE.matcher(k).matches()) ids.add(UUID.fromString(k));
      else slugs.add(k);
    }
    if (ids.isEmpty() && slugs.isEmpty()) return List.of();
    List<String> or = new ArrayList<>();
    MapSqlParameterSource params = new MapSqlParameterSource();
    if (!ids.isEmpty()) {
      or.add("p.id IN (:ids)");
      params.addValue("ids", ids);
    }
    if (!slugs.isEmpty()) {
      or.add("p.slug IN (:slugs)");
      params.addValue("slugs", slugs);
    }
    return jdbc.query(
        "SELECT " + AssistantProductRow.COLUMNS + " FROM products p WHERE p.\"deletedAt\" IS NULL AND ("
            + String.join(" OR ", or) + ")",
        params,
        AssistantProductRow::map);
  }
}
