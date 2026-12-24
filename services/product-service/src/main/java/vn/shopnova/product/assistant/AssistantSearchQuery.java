package vn.shopnova.product.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

/**
 * Truy vấn tìm sản phẩm "có chấm điểm liên quan" cho trợ lý AI. Assistant-service đã tách từ khóa
 * ({@code AssistantText}) và tự dò tên danh mục / thương hiệu / shop khớp từng từ (dữ liệu của service khác),
 * gửi sang đây dạng danh sách id; product-service chỉ chấm điểm trên bảng của mình.
 *
 * <p>Điểm mỗi từ: khớp tên sản phẩm = 2, khớp mô tả hoặc thuộc danh mục / thương hiệu / shop có tên khớp = 1.
 *
 * @param terms các từ khóa (tối đa 8)
 * @param minScore tổng điểm tối thiểu; null = 1 nếu có 1 từ, ngược lại nửa số từ (làm tròn lên)
 * @param categoryIds null = không lọc; rỗng = không sản phẩm nào (tên danh mục không khớp)
 * @param sort price_asc | price_desc | rating | discount | newest | (mặc định) bán chạy
 * @param limit 1–10, mặc định 6
 */
public record AssistantSearchQuery(
    @Size(max = 8) List<@Valid Term> terms,
    Integer minScore,
    @Size(max = 1000) List<UUID> categoryIds,
    UUID brandId,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    Boolean inStockOnly,
    UUID shopId,
    String sort,
    Integer limit) {

  /**
   * Một từ khóa.
   *
   * @param pattern regex PostgreSQL (đầu từ / nguyên từ) — do assistant dựng, truyền dạng tham số bind
   * @param accented từ có dấu → so khớp đúng dấu; không dấu → bỏ dấu cả hai bên ({@code f_unaccent})
   * @param required mã thông số (i9, m3...) — bắt buộc phải khớp
   * @param feature từ chỉ tính năng ("chống ồn") — phải khớp ít nhất 1 từ tính năng (lọc chặt)
   */
  public record Term(
      @NotBlank @Size(max = 200) String pattern,
      Boolean accented,
      @Size(max = 1000) List<UUID> categoryIds,
      @Size(max = 1000) List<UUID> brandIds,
      @Size(max = 1000) List<UUID> shopIds,
      Boolean required,
      Boolean feature) {

    // Cờ bỏ trống = false (Jackson 3 không cho null vào kiểu nguyên thủy)
    boolean isAccented() {
      return Boolean.TRUE.equals(accented);
    }

    boolean isRequired() {
      return Boolean.TRUE.equals(required);
    }

    boolean isFeature() {
      return Boolean.TRUE.equals(feature);
    }
  }

  static final String VISIBLE =
      "p.\"deletedAt\" IS NULL AND p.\"isActive\" = true AND p.\"approvalStatus\" = 'approved'";

  static final String EFFECTIVE_PRICE = "COALESCE(p.\"salePrice\", p.price)";

  /** Câu SQL đã dựng: điều kiện WHERE (sau VISIBLE), ORDER BY, tham số. */
  record Sql(String where, String orderBy, int limit, MapSqlParameterSource params) {}

  int effectiveLimit() {
    return Math.min(Math.max(limit != null ? limit : 6, 1), 10);
  }

  /** Dựng SQL (hàm thuần, không chạm DB — có test riêng). */
  Sql toSql() {
    List<String> where = new ArrayList<>();
    MapSqlParameterSource params = new MapSqlParameterSource();
    String relevance = null;
    List<Term> list = terms == null ? List.of() : terms;
    if (!list.isEmpty()) {
      List<String> parts = new ArrayList<>();
      for (int i = 0; i < list.size(); i++) {
        Term t = list.get(i);
        params.addValue("w" + i, t.pattern());
        String nameExpr = t.isAccented() ? "LOWER(p.name)" : "f_unaccent(LOWER(p.name))";
        String descExpr =
            t.isAccented() ? "LOWER(COALESCE(p.description, ''))" : "f_unaccent(LOWER(COALESCE(p.description, '')))";
        List<String> other = new ArrayList<>();
        other.add(descExpr + " ~ :w" + i);
        addIn(other, params, "p.\"categoryId\"", "tc" + i, t.categoryIds());
        addIn(other, params, "p.\"brandId\"", "tb" + i, t.brandIds());
        addIn(other, params, "p.\"shopId\"", "ts" + i, t.shopIds());
        parts.add(
            "(CASE WHEN " + nameExpr + " ~ :w" + i + " THEN 2 WHEN " + String.join(" OR ", other)
                + " THEN 1 ELSE 0 END)");
      }
      String score = String.join(" + ", parts);
      relevance = "(" + score + ")";
      int min = minScore != null ? minScore : list.size() == 1 ? 1 : (int) Math.ceil(list.size() / 2.0);
      where.add(relevance + " >= :minScore");
      params.addValue("minScore", min);
      List<String> feature = new ArrayList<>();
      for (int i = 0; i < list.size(); i++) {
        if (list.get(i).isRequired()) where.add(parts.get(i) + " > 0");
        if (list.get(i).isFeature()) feature.add(parts.get(i));
      }
      if (!feature.isEmpty()) where.add("(" + String.join(" + ", feature) + ") > 0");
    }
    if (categoryIds != null) {
      if (categoryIds.isEmpty()) {
        where.add("FALSE");
      } else {
        where.add("p.\"categoryId\" IN (:categoryIds)");
        params.addValue("categoryIds", categoryIds);
      }
    }
    if (brandId != null) {
      where.add("p.\"brandId\" = :brandId");
      params.addValue("brandId", brandId);
    }
    if (shopId != null) {
      where.add("p.\"shopId\" = :shopId");
      params.addValue("shopId", shopId);
    }
    if (minPrice != null) {
      where.add(EFFECTIVE_PRICE + " >= :minPrice");
      params.addValue("minPrice", minPrice);
    }
    if (maxPrice != null) {
      where.add(EFFECTIVE_PRICE + " <= :maxPrice");
      params.addValue("maxPrice", maxPrice);
    }
    if (Boolean.TRUE.equals(inStockOnly)) where.add("p.stock > 0");

    // Độ liên quan trước, sau đó mới tới tiêu chí khách chọn
    List<String> order = new ArrayList<>();
    if (relevance != null) order.add(relevance + " DESC");
    switch (sort == null ? "" : sort) {
      case "price_asc" -> order.add(EFFECTIVE_PRICE + " ASC");
      case "price_desc" -> order.add(EFFECTIVE_PRICE + " DESC");
      case "rating" -> {
        order.add("p.\"ratingAvg\" DESC");
        order.add("p.\"reviewCount\" DESC");
      }
      case "discount" ->
          order.add(
              "CASE WHEN p.\"salePrice\" IS NOT NULL AND p.\"salePrice\" < p.price AND p.price > 0"
                  + " THEN (p.price - p.\"salePrice\") / p.price ELSE 0 END DESC");
      case "newest" -> order.add("p.\"createdAt\" DESC");
      default -> order.add("p.\"soldCount\" DESC");
    }
    order.add("p.id");
    String whereSql = where.isEmpty() ? "" : " AND " + String.join(" AND ", where);
    return new Sql(whereSql, String.join(", ", order), effectiveLimit(), params);
  }

  private static void addIn(
      List<String> out, MapSqlParameterSource params, String column, String name, List<UUID> ids) {
    if (ids == null || ids.isEmpty()) return;
    out.add(column + " IN (:" + name + ")");
    params.addValue(name, ids);
  }

  /** Kết quả: tổng số khớp + trang đầu. */
  public record Result(long total, List<AssistantProductRow> items) {}
}
