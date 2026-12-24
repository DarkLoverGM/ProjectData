package vn.shopnova.assistant.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Port các test helper (pickMentionedProducts, looksEnglish) trong assistant.service.spec.ts. */
class ChatTextTest {

  static ProductCard card(String id, String name) {
    return new ProductCard(id, id, name, 1, null, null, 0, 1);
  }

  @Test
  void picksOnlyProductsMentionedInTheReply() {
    List<ProductCard> res =
        ChatText.pickMentionedProducts(
            "Bạn nên chọn **MacBook Air M3 13 inch** (16GB/512GB).",
            List.of(card("a", "Samsung Galaxy S25 Ultra 5G 512GB"), card("b", "MacBook Air M3 13 inch 16GB / 512GB")),
            List.of());
    assertThat(res).extracting(ProductCard::id).containsExactly("b");
  }

  @Test
  void detectsEnglishVsVietnamese() {
    assertThat(ChatText.looksEnglish("What is the cheapest watch you sell?")).isTrue();
    assertThat(ChatText.looksEnglish("Đồng hồ nào rẻ nhất?")).isFalse();
    assertThat(ChatText.looksEnglish("iphone 16 pro max")).isFalse();
  }

  @Test
  void matchesAProductReferredToByItsModelCode() {
    assertThat(
            ChatText.pickMentionedProducts(
                "Try the **Sony WH-1000XM5**, 6.990.000đ",
                List.of(card("s", "Tai nghe chống ồn Sony WH-1000XM5")),
                List.of()))
        .hasSize(1);
  }

  @Test
  void doesNotMatchOnSharedStorageSpecsAlone() {
    assertThat(
            ChatText.pickMentionedProducts(
                "**ASUS TUF Gaming F15 (16GB/512GB)**", List.of(card("l", "Lenovo IdeaPad Slim 5 16GB/512GB")), List.of()))
        .isEmpty();
  }

  @Test
  void forcedProductsAlwaysShow() {
    assertThat(ChatText.pickMentionedProducts("Bấm nút bên dưới", List.of(card("x", "Chuột Logitech")), List.of("x")))
        .extracting(ProductCard::id)
        .containsExactly("x");
  }

  @Test
  void formatsVndLikeToLocaleString() {
    assertThat(ChatText.formatVnd(50000)).isEqualTo("50.000");
    assertThat(ChatText.formatVnd(1234567.5)).isEqualTo("1.234.567,5");
  }
}
