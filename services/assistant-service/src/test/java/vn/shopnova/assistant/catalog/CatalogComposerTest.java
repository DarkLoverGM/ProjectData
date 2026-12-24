package vn.shopnova.assistant.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.assistant.catalog.CatalogComposer.SearchArgs;

class CatalogComposerTest {

  static final UUID PHONES = UUID.randomUUID();
  static final UUID IPHONE_CAT = UUID.randomUUID();
  static final UUID APPLE = UUID.randomUUID();
  static final UUID SHOP = UUID.randomUUID();
  static final UUID OWNER = UUID.randomUUID();

  static final Refs REFS =
      new Refs(
          List.of(new Refs.Category(PHONES, "Điện thoại", null), new Refs.Category(IPHONE_CAT, "iPhone", PHONES)),
          List.of(new Refs.Brand(APPLE, "Apple")),
          List.of(new Refs.Shop(SHOP, "Tai Nghe Xịn", "approved", 4.5, OWNER)));

  final CatalogApis apis = mock(CatalogApis.class);
  final RefData refData = mock(RefData.class);
  final CatalogComposer composer = new CatalogComposer(apis, refData);

  static ProductRow row(UUID id, String name, int price, Integer sale, UUID cat, UUID brand, UUID shop) {
    return new ProductRow(
        id, "slug-" + name.length(), "SKU", name, "Mô tả " + name, BigDecimal.valueOf(price),
        sale == null ? null : BigDecimal.valueOf(sale), 5, 10, 4.5, 2, null, "img.png", true, "approved",
        cat, brand, shop);
  }

  @SuppressWarnings("unchecked")
  static List<Map<String, Object>> terms(Map<String, Object> q) {
    return (List<Map<String, Object>>) q.get("terms");
  }

  @Test
  void matchesReferenceNamesWithoutAccentsAndExpandsChildCategories() {
    Map<String, Object> q =
        CatalogComposer.buildQuery(
            new SearchArgs("dien thoai apple", PHONES.toString(), null, null, 9e6, false, null, null), true, REFS);
    List<Map<String, Object>> t = terms(q);
    assertThat(t).extracting(m -> m.get("pattern")).hasSize(3);
    // "dien" (không dấu) khớp danh mục "Điện thoại" sau khi bỏ dấu; "apple" khớp thương hiệu
    assertThat(t.get(0)).containsEntry("accented", false).containsEntry("categoryIds", List.of(PHONES));
    assertThat(t.get(2)).containsEntry("brandIds", List.of(APPLE)).containsEntry("feature", false);
    assertThat(q.get("categoryIds")).isEqualTo(List.of(PHONES, IPHONE_CAT));
    assertThat(q.get("maxPrice")).isEqualTo(BigDecimal.valueOf(9e6));
    assertThat(q).containsEntry("limit", 6);
  }

  @Test
  void featureWordsAreStrictOnlyOnTheFirstPassAndCategoryNamesResolveToIds() {
    Map<String, Object> strict =
        CatalogComposer.buildQuery(new SearchArgs("tai nghe chống ồn", "iphone", null, null, null, false, null, 50.0),
            true, REFS);
    List<Map<String, Object>> t = terms(strict);
    // "tai", "nghe" là loại sản phẩm; "chống", "ồn" là tính năng
    assertThat(t).extracting(m -> m.get("feature")).containsExactly(false, false, true, true);
    assertThat(t.get(0)).containsEntry("shopIds", List.of(SHOP));
    assertThat(strict.get("categoryIds")).isEqualTo(List.of(IPHONE_CAT));
    assertThat(strict).containsEntry("limit", 10);
    Map<String, Object> relaxed =
        CatalogComposer.buildQuery(new SearchArgs("tai nghe chống ồn", null, null, null, null, false, null, null),
            false, REFS);
    assertThat(terms(relaxed)).extracting(m -> m.get("feature")).containsOnly(false);
  }

  @Test
  @SuppressWarnings("unchecked")
  void searchComposesNamesHighlightsAndRelaxesWhenStrictFeatureFilterFindsNothing() {
    UUID id = UUID.randomUUID();
    when(refData.orEmpty()).thenReturn(REFS);
    when(apis.searchProducts(any()))
        .thenReturn(new CatalogApis.SearchPage(0, List.of()))
        .thenReturn(new CatalogApis.SearchPage(1, List.of(row(id, "Tai nghe X", 1000000, 800000, PHONES, APPLE, SHOP))));
    when(apis.reviewHighlights(anyList()))
        .thenReturn(JsonMapper.builder().build().readTree("{\"" + id + "\":{\"praise\":\"Hay\"}}"));

    CatalogComposer.ToolResult res =
        composer.searchProducts(SearchArgs.from(JsonMapper.builder().build().readTree("{\"keyword\":\"tai nghe chống ồn\"}")));

    verify(apis, times(2)).searchProducts(any());
    Map<String, Object> result = (Map<String, Object>) res.result();
    assertThat(result).containsEntry("totalMatches", 1L).containsEntry("returned", 1);
    Map<String, Object> item = ((List<Map<String, Object>>) result.get("items")).get(0);
    assertThat(item)
        .containsEntry("sellingPrice", 800000L)
        .containsEntry("originalPrice", 1000000L)
        .containsEntry("discountPercent", 20L)
        .containsEntry("category", "Điện thoại")
        .containsEntry("brand", "Apple")
        .containsEntry("shop", "Tai Nghe Xịn");
    assertThat(item.get("reviewHighlights").toString()).contains("Hay");
    assertThat(res.cards()).hasSize(1);
    assertThat(res.cards().get(0)).containsEntry("thumbnailUrl", "img.png");
  }

  @Test
  @SuppressWarnings("unchecked")
  void resolveAddsShopOwnerFromShopServiceAndPlatformProductsHaveNoShop() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    when(refData.orEmpty()).thenReturn(REFS);
    when(apis.resolveProducts(anyList()))
        .thenReturn(List.of(row(a, "A", 100, null, null, null, SHOP), row(b, "B", 200, null, null, null, null)));
    List<Map<String, Object>> out = composer.resolve(List.of("x", "y"));
    assertThat(out.get(0)).containsEntry("shopName", "Tai Nghe Xịn").containsEntry("shopOwnerId", OWNER)
        .containsEntry("visible", true).containsEntry("sellingPrice", 100L);
    assertThat(out.get(1)).containsEntry("shopName", null).containsEntry("shopOwnerId", null);
    ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
    verify(apis).resolveProducts(keys.capture());
    assertThat(keys.getValue()).containsExactly("x", "y");
  }
}
