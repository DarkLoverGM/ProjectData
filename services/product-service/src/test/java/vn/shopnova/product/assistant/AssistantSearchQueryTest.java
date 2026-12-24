package vn.shopnova.product.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.product.assistant.AssistantSearchQuery.Term;

class AssistantSearchQueryTest {

  static Term term(String pattern, boolean accented, List<UUID> cats, boolean required, boolean feature) {
    return new Term(pattern, accented, cats, null, null, required, feature);
  }

  @Test
  void scoresNameTwiceAndDescriptionOrMatchingReferencesOnce() {
    UUID cat = UUID.randomUUID();
    AssistantSearchQuery q =
        new AssistantSearchQuery(
            List.of(term("(^|x)tai", false, List.of(cat), false, false), term("(^|x)ồn", true, null, false, true)),
            null, null, null, null, null, null, null, null, null);
    AssistantSearchQuery.Sql sql = q.toSql();

    assertThat(sql.where())
        .contains("CASE WHEN f_unaccent(LOWER(p.name)) ~ :w0 THEN 2")
        .contains("p.\"categoryId\" IN (:tc0)")
        .contains("CASE WHEN LOWER(p.name) ~ :w1 THEN 2")
        // 2 từ -> tối thiểu 1 điểm; từ tính năng phải khớp
        .contains(">= :minScore")
        .endsWith("> 0");
    assertThat(sql.params().getValue("minScore")).isEqualTo(1);
    assertThat(sql.params().getValue("tc0")).isEqualTo(List.of(cat));
    assertThat(sql.orderBy()).endsWith("p.\"soldCount\" DESC, p.id");
    assertThat(sql.limit()).isEqualTo(6);
  }

  @Test
  void specCodesAreRequiredAndEmptyCategoryListMatchesNothing() {
    AssistantSearchQuery q =
        new AssistantSearchQuery(
            List.of(term("i9", false, null, true, false)), null, List.of(), null,
            BigDecimal.ONE, null, Boolean.TRUE, null, "price_asc", 50);
    AssistantSearchQuery.Sql sql = q.toSql();
    assertThat(sql.where()).contains("> 0").contains("FALSE").contains(":minPrice").contains("p.stock > 0");
    assertThat(sql.orderBy()).contains("COALESCE(p.\"salePrice\", p.price) ASC");
    assertThat(sql.limit()).isEqualTo(10);
  }
}
