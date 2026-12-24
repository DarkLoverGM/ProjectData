package vn.shopnova.review.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.review.CommentService;

class ProductEventsHandlerTest {

  private final JsonMapper mapper = JsonMapper.builder().build();

  @Test
  void deletedAtIsTruncatedToPostgresPrecision() {
    var p = mapper.readTree("{\"productId\":\"x\",\"deletedAt\":\"2026-03-04T05:06:07.123456789Z\"}");
    assertThat(ProductEventsHandler.deletedAt(p)).isEqualTo(Instant.parse("2026-03-04T05:06:07.123456Z"));
    assertThat(ProductEventsHandler.deletedAt(mapper.readTree("{\"deletedAt\":null}"))).isNull();
    assertThat(ProductEventsHandler.deletedAt(mapper.readTree("{}"))).isNull();
  }

  @Test
  void ratingRoundedToOneDecimal() {
    assertThat(CommentService.roundRating(4.25)).isEqualTo(4.3);
    assertThat(CommentService.roundRating(4.333)).isEqualTo(4.3);
    assertThat(CommentService.roundRating(0)).isEqualTo(0.0);
  }
}
