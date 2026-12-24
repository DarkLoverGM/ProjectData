package vn.shopnova.assistant.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import vn.shopnova.assistant.catalog.AssistantText.ProductCategory;
import vn.shopnova.assistant.catalog.AssistantText.Topic;
import vn.shopnova.assistant.catalog.AssistantText.Turn;

/** Port các test hàm thuần trong assistant.service.spec.ts (NestJS). */
class AssistantTextTest {

  @Nested
  class KeywordTerms {
    @Test
    void keepsOnlyTheSpecCodeFromGenericHardwareWording() {
      assertThat(AssistantText.keywordTerms("những thiết bị có chip i9")).containsExactly("i9");
      assertThat(AssistantText.keywordTerms("laptop chip i9")).containsExactly("laptop", "i9");
      assertThat(AssistantText.keywordTerms("điện thoại snapdragon 8 gen 3"))
          .containsExactly("8 gen 3", "điện", "thoại", "snapdragon");
      assertThat(AssistantText.keywordTerms("máy tính bảng 7+ Gen 3")).contains("7+ gen 3");
      assertThat(AssistantText.keywordTerms("snapdragon 8 elite")).containsExactly("8 elite", "snapdragon");
      assertThat(List.of("i9", "m3", "s25", "1000xm5", "16gb")).allMatch(AssistantText::isSpecCode);
      assertThat(List.of("laptop", "core", "27")).noneMatch(AssistantText::isSpecCode);
    }

    @Test
    void dropsFillerWordsFromNaturalQuestions() {
      assertThat(AssistantText.keywordTerms("Máy ảnh nào hợp để quay vlog?"))
          .containsExactly("máy", "ảnh", "quay", "vlog");
      assertThat(AssistantText.keywordTerms("điện thoại pin trâu dưới 5 triệu"))
          .containsExactly("điện", "thoại", "pin", "trâu");
    }
  }

  @Test
  void wordPatternMatchesWholeShortWordsAndWordPrefixesOnly() {
    Function<String, Pattern> re =
        w ->
            Pattern.compile(
                AssistantText.wordPattern(w).replace("[[:space:][:punct:]]", "[\\s\\p{P}]"),
                Pattern.UNICODE_CHARACTER_CLASS);
    assertThat(re.apply("ho").matcher("iphone 16").find()).isFalse();
    assertThat(re.apply("hồ").matcher("đồng hồ thông minh").find()).isTrue();
    assertThat(re.apply("airpod").matcher("apple airpods 4").find()).isTrue();
    assertThat(re.apply("c++").matcher("lập trình c++ tốt").find()).isTrue();
  }

  @Test
  void parsePriceRangeExtractsRangesFromNaturalQuestions() {
    assertThat(AssistantText.parsePriceRange("điện thoại pin trâu dưới 5 triệu").maxPrice()).isEqualTo(5_000_000L);
    AssistantText.PriceRange around = AssistantText.parsePriceRange("laptop tầm 20tr");
    assertThat(around.minPrice()).isEqualTo(16_000_000L);
    assertThat(around.maxPrice()).isEqualTo(23_000_000L);
    AssistantText.PriceRange range = AssistantText.parsePriceRange("tai nghe từ 1 đến 2,5 triệu");
    assertThat(range.minPrice()).isEqualTo(1_000_000L);
    assertThat(range.maxPrice()).isEqualTo(2_500_000L);
    assertThat(AssistantText.parsePriceRange("gaming mouse under 1 million").maxPrice()).isEqualTo(1_000_000L);
    assertThat(AssistantText.parsePriceRange("chuột dưới 500k").maxPrice()).isEqualTo(500_000L);
    assertThat(AssistantText.parsePriceRange("iPhone 16 Pro Max").maxPrice()).isNull();
  }

  @Test
  void parseSortHintDetectsSortingIntentAndStripsIt() {
    AssistantText.SortHint a = AssistantText.parseSortHint("Đồng hồ nào rẻ nhất?");
    assertThat(a.sort()).isEqualTo("price_asc");
    assertThat(AssistantText.keywordTerms(a.rest())).containsExactly("đồng", "hồ");
    assertThat(AssistantText.parseSortHint("Sản phẩm nào đang giảm giá sâu nhất?").sort()).isEqualTo("discount");
    AssistantText.SortHint en = AssistantText.parseSortHint("What is the cheapest watch you sell?");
    assertThat(en.sort()).isEqualTo("price_asc");
    assertThat(AssistantText.keywordTerms(en.rest())).containsExactly("watch");
    assertThat(AssistantText.parseSortHint("tai nghe chống ồn").sort()).isNull();
  }

  @Test
  void productNounsSplitsComboQuestions() {
    assertThat(AssistantText.productNouns("Mình có 15 triệu, tư vấn combo chuột bàn phím đồng hồ"))
        .containsExactly("đồng hồ", "chuột", "bàn phím");
    assertThat(AssistantText.productNouns("tai nghe chống ồn")).containsExactly("tai nghe");
  }

  @Nested
  class ConversationTopic {
    final UUID p1 = UUID.randomUUID();
    final UUID laptop = UUID.randomUUID();
    final Function<List<UUID>, List<ProductCategory>> lookup =
        ids -> List.of(new ProductCategory(p1, laptop, "Laptop"));

    Topic topicOf(String text, List<Turn> history) {
      return AssistantText.conversationTopic(text, AssistantText.productNouns(text), history, lookup);
    }

    @Test
    void keepsTheProductTypeOfThePreviousAnswerForShortFollowUps() {
      List<Turn> history =
          List.of(
              new Turn("user", "hiện tại có những con có chip i9 không?", null),
              new Turn("model", "ASUS ROG Strix G16…", List.of(p1)));
      // "có màn hình" là thuộc tính, không phải khách hỏi mua màn hình
      assertThat(topicOf("có những con nào có màn hình full hd không?", history))
          .isEqualTo(new Topic(null, laptop, "Laptop"));
      assertThat(topicOf("con nào rẻ hơn không?", history).label()).isEqualTo("Laptop");
    }

    @Test
    void usesTheNounFromAnEarlierUserMessage() {
      assertThat(
              topicOf(
                  "có con nào có camera tốt không?",
                  List.of(new Turn("user", "tư vấn điện thoại pin trâu", null), new Turn("model", "...", null))))
          .isEqualTo(new Topic("điện thoại", null, "điện thoại"));
    }

    @Test
    void switchesTopicWhenTheCustomerNamesAProductType() {
      List<Turn> history = List.of(new Turn("user", "laptop i9", null), new Turn("model", "...", List.of(p1)));
      assertThat(topicOf("có màn hình nào 27 inch không?", history)).isNull();
      assertThat(topicOf("còn tai nghe thì sao?", history)).isNull();
      assertThat(topicOf("phí ship bao nhiêu", history)).isNull();
    }
  }
}
