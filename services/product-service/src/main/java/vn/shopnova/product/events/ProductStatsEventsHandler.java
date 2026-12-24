package vn.shopnova.product.events;

import static vn.shopnova.product.events.Payloads.uuid;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;

/**
 * Cập nhật cột "mượn" từ service khác (CONTRACTS.md §4):
 *
 * <ul>
 *   <li>{@code review.stats-changed {productId, ratingAvg, reviewCount}} → ghi đè ratingAvg, reviewCount
 *       (giá trị tuyệt đối nên xử lý lại không sai).
 *   <li>{@code campaign.registration-approved {registrationId, productId, campaignPrice}} →
 *       {@code salePrice = campaignPrice}, {@code isFeatured = true} (như NestJS; chỉ sản phẩm chưa xóa).
 * </ul>
 */
@Component
public class ProductStatsEventsHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(ProductStatsEventsHandler.class);

  public static final String REVIEW_STATS_CHANGED = "review.stats-changed";
  public static final String REGISTRATION_APPROVED = "campaign.registration-approved";

  private final JdbcTemplate jdbc;

  public ProductStatsEventsHandler(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(REVIEW_STATS_CHANGED, REGISTRATION_APPROVED);
  }

  @Override
  public void handle(DomainEvent event) {
    JsonNode p = event.payload();
    UUID productId = uuid(p, "productId");
    if (productId == null) return;
    switch (event.type()) {
      case REVIEW_STATS_CHANGED -> {
        double avg = p.path("ratingAvg").asDouble(0);
        int count = p.path("reviewCount").asInt(0);
        jdbc.update(
            "UPDATE products SET \"ratingAvg\" = ?, \"reviewCount\" = ?, \"updatedAt\" = now() WHERE id = ?",
            avg, count, productId);
      }
      case REGISTRATION_APPROVED -> {
        JsonNode price = p.path("campaignPrice");
        if (price.isMissingNode() || price.isNull()) return;
        int n =
            jdbc.update(
                "UPDATE products SET \"salePrice\" = ?, \"isFeatured\" = true, \"updatedAt\" = now()"
                    + " WHERE id = ? AND \"deletedAt\" IS NULL",
                new BigDecimal(price.asString()), productId);
        if (n == 0) log.warn("campaign.registration-approved: sản phẩm {} không còn (bỏ qua)", productId);
      }
      default -> { }
    }
  }
}
