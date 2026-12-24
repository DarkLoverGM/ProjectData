package vn.shopnova.campaign;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — campaign / assistant). Chỉ dữ liệu {@code campaign} +
 * {@code campaign_product}; tên / giá / trạng thái sản phẩm do assistant lấy từ product-service.
 * "Đang diễn ra" = chưa xóa mềm + {@code isActive} + {@code startDate <= now <= endDate}.
 */
@RestController
@RequestMapping("/internal/assistant/campaigns")
public class InternalAssistantCampaignController {

  public record ProductEntry(UUID productId, BigDecimal campaignPrice) {}

  public record ActiveCampaign(
      String name, String description, Instant startDate, Instant endDate, int minDiscountPercent,
      List<ProductEntry> products) {}

  public record UpcomingCampaign(String name, Instant startDate, Instant endDate) {}

  public record Overview(List<ActiveCampaign> active, List<UpcomingCampaign> upcoming) {}

  public record ProductCampaign(String name, Instant endDate, BigDecimal campaignPrice) {}

  private static final String RUNNING =
      "c.\"deletedAt\" IS NULL AND c.\"isActive\" = true AND c.\"startDate\" <= now() AND c.\"endDate\" >= now()";

  private final NamedParameterJdbcTemplate jdbc;

  public InternalAssistantCampaignController(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * list_active_campaigns: sự kiện đang diễn ra (sắp hết trước) kèm đăng ký đã duyệt (cũ trước), và tối đa 5
   * sự kiện sắp diễn ra.
   */
  @GetMapping
  @Transactional(readOnly = true)
  public Overview overview() {
    Map<UUID, ActiveCampaign> active = new LinkedHashMap<>();
    jdbc.query(
        "SELECT c.id, c.name, c.description, c.\"startDate\", c.\"endDate\", c.\"minDiscountPercent\","
            + " cp.\"productId\", cp.\"campaignPrice\" FROM campaign c"
            + " LEFT JOIN campaign_product cp ON cp.\"campaignId\" = c.id AND cp.status = 'approved'"
            + " WHERE " + RUNNING
            + " ORDER BY c.\"endDate\" ASC, c.id, cp.\"createdAt\" ASC",
        (ResultSet rs) -> {
          UUID id = rs.getObject("id", UUID.class);
          ActiveCampaign camp = active.get(id);
          if (camp == null) {
            camp =
                new ActiveCampaign(
                    rs.getString("name"),
                    rs.getString("description"),
                    instant(rs, "startDate"),
                    instant(rs, "endDate"),
                    rs.getInt("minDiscountPercent"),
                    new ArrayList<>());
            active.put(id, camp);
          }
          UUID productId = rs.getObject("productId", UUID.class);
          if (productId != null) camp.products().add(new ProductEntry(productId, rs.getBigDecimal("campaignPrice")));
        });
    List<UpcomingCampaign> upcoming =
        jdbc.query(
            "SELECT name, \"startDate\", \"endDate\" FROM campaign WHERE \"deletedAt\" IS NULL"
                + " AND \"isActive\" = true AND \"startDate\" > now() ORDER BY \"startDate\" ASC LIMIT 5",
            (rs, i) -> new UpcomingCampaign(rs.getString("name"), instant(rs, "startDate"), instant(rs, "endDate")));
    return new Overview(new ArrayList<>(active.values()), upcoming);
  }

  /** get_product_detail: sự kiện đang diễn ra mà sản phẩm có đăng ký đã duyệt. */
  @GetMapping("/by-product/{productId}")
  @Transactional(readOnly = true)
  public List<ProductCampaign> byProduct(@PathVariable UUID productId) {
    return jdbc.query(
        "SELECT c.name, c.\"endDate\", cp.\"campaignPrice\" FROM campaign c"
            + " JOIN campaign_product cp ON cp.\"campaignId\" = c.id AND cp.\"productId\" = :pid"
            + " AND cp.status = 'approved' WHERE " + RUNNING,
        new MapSqlParameterSource("pid", productId),
        (rs, i) -> new ProductCampaign(rs.getString("name"), instant(rs, "endDate"), rs.getBigDecimal("campaignPrice")));
  }

  private static Instant instant(ResultSet rs, String col) throws SQLException {
    Timestamp t = rs.getTimestamp(col);
    return t == null ? null : t.toInstant();
  }
}
