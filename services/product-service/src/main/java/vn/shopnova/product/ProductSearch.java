package vn.shopnova.product;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.product.ref.CategorySummary;
import vn.shopnova.product.ref.RefDataClient;
import vn.shopnova.product.ref.SpecField;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;

/** Truy vấn SQL động: danh sách sản phẩm có lọc / tìm kiếm / sắp xếp, và spec-facets. */
@Component
public class ProductSearch {

  private final NamedParameterJdbcTemplate jdbc;
  private final ProductRepository products;
  private final RefDataClient refs;
  private final ProductRelations relations;

  public ProductSearch(
      NamedParameterJdbcTemplate jdbc,
      ProductRepository products,
      RefDataClient refs,
      ProductRelations relations) {
    this.jdbc = jdbc;
    this.products = products;
    this.refs = refs;
    this.relations = relations;
  }

  @Transactional(readOnly = true)
  public Paginated<Product> findAll(ProductQuery query) {
    PageQuery page = PageQuery.of(query.page(), query.limit());
    List<ProductSpecs.SpecFilter> specFilters = ProductSpecs.parseFilter(query.specs());

    List<String> where = new ArrayList<>();
    MapSqlParameterSource params = new MapSqlParameterSource();
    where.add("p.\"deletedAt\" IS NULL");
    if (!"true".equals(query.includeInactive())) {
      where.add("p.\"isActive\" = true");
      where.add("p.\"approvalStatus\" = 'approved'");
    }
    if (query.categoryId() != null) {
      where.add("p.\"categoryId\" = :categoryId");
      params.addValue("categoryId", UUID.fromString(query.categoryId()));
    }
    if (query.brandId() != null) {
      where.add("p.\"brandId\" = :brandId");
      params.addValue("brandId", UUID.fromString(query.brandId()));
    }
    if (query.minPrice() != null) {
      where.add("COALESCE(p.\"salePrice\", p.price) >= :minPrice");
      params.addValue("minPrice", query.minPrice());
    }
    if (query.maxPrice() != null) {
      where.add("COALESCE(p.\"salePrice\", p.price) <= :maxPrice");
      params.addValue("maxPrice", query.maxPrice());
    }
    if ("true".equals(query.featured())) where.add("p.\"isFeatured\" = true");

    // Lọc thông số: @> cho so khớp giá trị (dùng GIN index), biểu thức numeric cho khoảng
    for (int i = 0; i < specFilters.size(); i++) {
      ProductSpecs.SpecFilter f = specFilters.get(i);
      if (f instanceof ProductSpecs.ValuesFilter vf) {
        List<String> json = vf.containmentJson();
        List<String> ors = new ArrayList<>();
        for (int j = 0; j < json.size(); j++) {
          String name = "sv" + i + "_" + j;
          params.addValue(name, json.get(j));
          ors.add("p.specs @> CAST(:" + name + " AS jsonb)");
        }
        where.add("(" + String.join(" OR ", ors) + ")");
      } else if (f instanceof ProductSpecs.RangeFilter rf) {
        String expr = ProductSpecs.numericExpr("p", "sk" + i);
        params.addValue("sk" + i, rf.key());
        if (rf.min() != null) {
          where.add(expr + " >= :smin" + i);
          params.addValue("smin" + i, rf.min());
        }
        if (rf.max() != null) {
          where.add(expr + " <= :smax" + i);
          params.addValue("smax" + i, rf.max());
        }
      }
    }

    if (query.q() != null && !query.q().isBlank()) {
      params.addValue("term", "%" + query.q().strip().toLowerCase() + "%");
      where.add(
          "(LOWER(p.name) LIKE :term OR LOWER(p.sku) LIKE :term OR LOWER(p.description) LIKE :term"
              + " OR EXISTS (SELECT 1 FROM jsonb_each_text(p.specs) s WHERE LOWER(s.value) LIKE :term))");
    }

    String order =
        switch (query.sort() == null ? "newest" : query.sort()) {
          case "price_asc" -> "COALESCE(p.\"salePrice\", p.price) ASC";
          case "price_desc" -> "COALESCE(p.\"salePrice\", p.price) DESC";
          case "best_selling" -> "p.\"soldCount\" DESC";
          case "rating" -> "p.\"ratingAvg\" DESC";
          default -> "p.\"createdAt\" DESC";
        };
    String whereSql = String.join(" AND ", where);

    Long total =
        jdbc.queryForObject("SELECT COUNT(*) FROM products p WHERE " + whereSql, params, Long.class);
    params.addValue("limit", page.limit());
    params.addValue("offset", page.skip());
    List<UUID> ids =
        jdbc.queryForList(
            "SELECT p.id FROM products p WHERE " + whereSql + " ORDER BY " + order
                + ", p.id LIMIT :limit OFFSET :offset",
            params,
            UUID.class);

    Map<UUID, Product> byId =
        products.findAllById(ids).stream().collect(Collectors.toMap(p -> p.id, Function.identity()));
    List<Product> items = ids.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
    relations.attach(items, ProductRelations.Rel.CATEGORY, ProductRelations.Rel.BRAND, ProductRelations.Rel.SHOP);
    return Paginated.of(items, total == null ? 0 : total, page);
  }

  /**
   * Thống kê giá trị thông số trong một danh mục để dựng bộ lọc: select/text → giá trị + số sản
   * phẩm, number → min/max, boolean → số sản phẩm có.
   */
  @Transactional(readOnly = true)
  public Map<String, Object> specFacets(UUID categoryId) {
    // Mẫu thông số thuộc category-service (qua cache); service đó lỗi → 503
    CategorySummary category = refs.categories(List.of(categoryId)).get(categoryId);
    if (category == null || category.deleted()) throw ApiException.notFound("Không tìm thấy danh mục");
    String base =
        " FROM products p WHERE p.\"deletedAt\" IS NULL AND p.\"categoryId\" = :categoryId"
            + " AND p.\"isActive\" = true AND p.\"approvalStatus\" = 'approved'";

    List<Object> facets = new ArrayList<>();
    for (SpecField field : category.fields()) {
      if (!field.isFilterable()) continue;
      MapSqlParameterSource params =
          new MapSqlParameterSource().addValue("categoryId", categoryId).addValue("k", field.key());
      Map<String, Object> facet = fieldMap(field);
      if ("number".equals(field.type())) {
        String expr = ProductSpecs.numericExpr("p", "k");
        Map<String, Object> row =
            jdbc.queryForMap("SELECT MIN(" + expr + ")::float AS min, MAX(" + expr + ")::float AS max" + base, params);
        if (row.get("min") == null) continue;
        facet.put("min", row.get("min"));
        facet.put("max", row.get("max"));
      } else if ("boolean".equals(field.type())) {
        params.addValue("obj", "{\"" + field.key() + "\":true}");
        Integer count =
            jdbc.queryForObject(
                "SELECT COUNT(*)::int" + base + " AND p.specs @> CAST(:obj AS jsonb)", params, Integer.class);
        if (count == null || count == 0) continue;
        facet.put("count", count);
      } else {
        List<Map<String, Object>> rows =
            new ArrayList<>(
                jdbc.queryForList(
                    "SELECT p.specs ->> :k AS value, COUNT(*)::int AS count" + base
                        + " AND p.specs ->> :k IS NOT NULL GROUP BY 1 ORDER BY count DESC",
                    params));
        if (rows.isEmpty()) continue;
        if ("select".equals(field.type()) && field.options() != null) {
          // Giữ thứ tự giá trị như trong mẫu (128GB, 256GB, 512GB...)
          Map<String, Integer> order = new LinkedHashMap<>();
          for (int i = 0; i < field.options().size(); i++) order.putIfAbsent(field.options().get(i), i);
          rows.sort(
              (a, b) ->
                  Integer.compare(
                      order.getOrDefault((String) a.get("value"), 999),
                      order.getOrDefault((String) b.get("value"), 999)));
        }
        facet.put("values", rows);
      }
      facets.add(facet);
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("categoryId", categoryId);
    out.put("fields", facets);
    return out;
  }

  private static Map<String, Object> fieldMap(SpecField f) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("key", f.key());
    m.put("label", f.label());
    m.put("type", f.type());
    if (f.unit() != null) m.put("unit", f.unit());
    if (f.options() != null) m.put("options", f.options());
    m.put("filterable", f.isFilterable());
    m.put("required", f.isRequired());
    return m;
  }
}
