package vn.shopnova.review.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API nội bộ cho assistant-service (CONTRACTS.md §3 — review / assistant). Chỉ tính trên bình luận gốc
 * (không phải trả lời) chưa xóa mềm của bảng {@code comment}; tên sản phẩm / điểm trung bình do assistant
 * lấy từ product-service.
 */
@RestController
@RequestMapping("/internal/assistant/reviews")
public class InternalAssistantReviewController {

  private final NamedParameterJdbcTemplate jdbc;

  public InternalAssistantReviewController(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  record C(Integer rating, boolean verified, String content, Instant date) {}

  /**
   * get_product_reviews: thống kê 200 bình luận gần nhất của sản phẩm —
   * {@code {ratedCount, commentCount, distribution, recent (8), negative (≤3 sao, 5)}}.
   */
  @GetMapping("/{productId}")
  @Transactional(readOnly = true)
  public Map<String, Object> summary(@PathVariable UUID productId) {
    List<C> all =
        jdbc.query(
            "SELECT rating, \"isVerifiedPurchase\", content, \"createdAt\" FROM comment"
                + " WHERE \"productId\" = :pid AND \"parentId\" IS NULL AND \"deletedAt\" IS NULL"
                + " ORDER BY \"createdAt\" DESC LIMIT 200",
            new MapSqlParameterSource("pid", productId),
            (rs, i) -> {
              Timestamp t = rs.getTimestamp("createdAt");
              return new C(
                  (Integer) rs.getObject("rating"),
                  rs.getBoolean("isVerifiedPurchase"),
                  rs.getString("content"),
                  t == null ? null : t.toInstant());
            });
    return summarize(all);
  }

  static Map<String, Object> summarize(List<C> all) {
    List<C> rated = all.stream().filter(c -> c.rating() != null).toList();
    Map<String, Integer> distribution = new LinkedHashMap<>();
    for (String k : List.of("5", "4", "3", "2", "1")) distribution.put(k, 0);
    for (C c : rated) distribution.merge(String.valueOf(c.rating()), 1, Integer::sum);
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("ratedCount", rated.size());
    m.put("commentCount", all.size());
    m.put("distribution", distribution);
    m.put("recent", all.stream().limit(8).map(InternalAssistantReviewController::pick).toList());
    m.put(
        "negative",
        rated.stream().filter(c -> c.rating() <= 3).limit(5).map(InternalAssistantReviewController::pick).toList());
    return m;
  }

  private static Map<String, Object> pick(C c) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("rating", c.rating());
    m.put("verifiedPurchase", c.verified());
    m.put("content", slice(c.content(), 400));
    m.put("date", c.date());
    return m;
  }

  static String slice(String s, int max) {
    if (s == null) return "";
    return s.length() <= max ? s : s.substring(0, max);
  }

  public record HighlightsBody(@NotNull @Size(max = 50) List<UUID> productIds) {}

  /**
   * Tóm tắt đánh giá cho kết quả tìm kiếm: trong {@code 8 × số sản phẩm} bình luận mới nhất của các sản phẩm,
   * lấy 1 lời khen (≥ 4 sao) và 1 lời chê (≤ 3 sao) gần nhất mỗi sản phẩm. Sản phẩm không có → không có khóa.
   */
  @PostMapping("/highlights")
  @ResponseStatus(HttpStatus.OK)
  @Transactional(readOnly = true)
  public Map<UUID, Map<String, Object>> highlights(@Valid @RequestBody HighlightsBody body) {
    Map<UUID, Map<String, Object>> map = new LinkedHashMap<>();
    List<UUID> ids = body.productIds().stream().filter(java.util.Objects::nonNull).distinct().toList();
    if (ids.isEmpty()) return map;
    MapSqlParameterSource params = new MapSqlParameterSource("ids", ids).addValue("take", ids.size() * 8);
    jdbc.query(
        "SELECT \"productId\", rating, content FROM comment WHERE \"productId\" IN (:ids)"
            + " AND \"parentId\" IS NULL AND \"deletedAt\" IS NULL ORDER BY \"createdAt\" DESC LIMIT :take",
        params,
        (ResultSet rs) -> {
          Integer rating = (Integer) rs.getObject("rating");
          if (rating == null) return;
          UUID pid = rs.getObject("productId", UUID.class);
          String content = rs.getString("content");
          Map<String, Object> h = map.computeIfAbsent(pid, k -> new LinkedHashMap<>());
          if (rating >= 4 && !h.containsKey("praise")) h.put("praise", slice(content, 120));
          if (rating <= 3 && !h.containsKey("complaint")) h.put("complaint", slice(content, 120));
        });
    return map;
  }
}
