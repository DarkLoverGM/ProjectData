package vn.shopnova.shop;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.error.ApiException;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — shop / assistant). Chỉ dữ liệu bảng {@code shop};
 * sản phẩm nổi bật / số sản phẩm của shop do assistant lấy từ product-service.
 */
@RestController
@RequestMapping("/internal/assistant/shops")
public class InternalAssistantShopController {

  /** Bản gọn của mọi shop (mọi trạng thái): dò tên shop khớp từ khóa, tên / điểm / chủ shop của sản phẩm. */
  public record ShopBrief(UUID id, String name, String status, double ratingAvg, UUID ownerId) {}

  public record ShopInfo(
      UUID id, String name, String description, String status, double ratingAvg, int penaltyPoints,
      Instant createdAt) {}

  public record ShopContact(UUID id, String name, UUID ownerId) {}

  private final NamedParameterJdbcTemplate jdbc;

  public InternalAssistantShopController(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping
  public List<ShopBrief> list() {
    return jdbc.query(
        "SELECT id, name, status, \"ratingAvg\", \"ownerId\" FROM shop ORDER BY \"ratingAvg\" DESC, name, id",
        (rs, i) ->
            new ShopBrief(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("status"),
                rs.getDouble("ratingAvg"),
                rs.getObject("ownerId", UUID.class)));
  }

  /** get_shop_info: shop (mọi trạng thái) có tên chứa {@code name}, điểm cao nhất trước; 404 nếu không có. */
  @GetMapping("/info")
  public ShopInfo info(@RequestParam String name) {
    List<ShopInfo> rows =
        jdbc.query(
            "SELECT id, name, description, status, \"ratingAvg\", \"penaltyPoints\", \"createdAt\" FROM shop"
                + " WHERE LOWER(name) LIKE :n ORDER BY \"ratingAvg\" DESC LIMIT 1",
            new MapSqlParameterSource("n", "%" + name.trim().toLowerCase(Locale.ROOT) + "%"),
            (rs, i) -> {
              Timestamp created = rs.getTimestamp("createdAt");
              return new ShopInfo(
                  rs.getObject("id", UUID.class),
                  rs.getString("name"),
                  rs.getString("description"),
                  rs.getString("status"),
                  rs.getDouble("ratingAvg"),
                  rs.getInt("penaltyPoints"),
                  created == null ? null : created.toInstant());
            });
    if (rows.isEmpty()) throw ApiException.notFound("Không tìm thấy gian hàng");
    return rows.get(0);
  }

  /** propose_action contact_seller: shop ĐÃ DUYỆT đầu tiên có tên chứa {@code name} (ILIKE); 404 nếu không có. */
  @GetMapping("/contact")
  public ShopContact contact(@RequestParam String name) {
    List<ShopContact> rows =
        jdbc.query(
            "SELECT id, name, \"ownerId\" FROM shop WHERE status = 'approved' AND name ILIKE :n LIMIT 1",
            new MapSqlParameterSource("n", "%" + name + "%"),
            (rs, i) ->
                new ShopContact(
                    rs.getObject("id", UUID.class), rs.getString("name"), rs.getObject("ownerId", UUID.class)));
    if (rows.isEmpty()) throw ApiException.notFound("Không tìm thấy gian hàng");
    return rows.get(0);
  }
}
