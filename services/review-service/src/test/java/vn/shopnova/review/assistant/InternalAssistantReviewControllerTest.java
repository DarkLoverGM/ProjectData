package vn.shopnova.review.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.shopnova.review.assistant.InternalAssistantReviewController.C;

class InternalAssistantReviewControllerTest {

  @Test
  @SuppressWarnings("unchecked")
  void summarizesDistributionRecentAndNegativeReviews() {
    Instant now = Instant.now();
    List<C> all =
        List.of(
            new C(5, true, "Tuyệt", now),
            new C(null, false, "Còn hàng không?", now),
            new C(2, false, "x".repeat(500), now),
            new C(3, true, "Tạm", now));
    Map<String, Object> s = InternalAssistantReviewController.summarize(all);
    assertThat(s).containsEntry("ratedCount", 3).containsEntry("commentCount", 4);
    assertThat(s.get("distribution")).isEqualTo(Map.of("5", 1, "4", 0, "3", 1, "2", 1, "1", 0));
    assertThat((List<?>) s.get("recent")).hasSize(4);
    List<Map<String, Object>> negative = (List<Map<String, Object>>) s.get("negative");
    assertThat(negative).extracting(m -> m.get("rating")).containsExactly(2, 3);
    assertThat((String) negative.get(0).get("content")).hasSize(400);
  }
}
