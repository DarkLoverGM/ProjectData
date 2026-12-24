package vn.shopnova.review.events;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.review.CommentRepository;

/**
 * Vòng đời sản phẩm (phát bởi product-service) → bình luận của sản phẩm đó:
 *
 * <ul>
 *   <li>{@code product.deleted {productId, deletedAt}}: xóa mềm các bình luận đang hiện với CÙNG mốc
 *       {@code deletedAt} của sản phẩm
 *   <li>{@code product.restored {productId, deletedAt}}: chỉ khôi phục bình luận có đúng mốc đó (bình luận
 *       người dùng tự xóa trước đó vẫn bị xóa)
 *   <li>{@code product.purged {productId}}: xóa hẳn
 * </ul>
 * Idempotent: chạy lại không đổi kết quả.
 */
@Component
public class ProductEventsHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(ProductEventsHandler.class);

  public static final String PRODUCT_DELETED = "product.deleted";
  public static final String PRODUCT_RESTORED = "product.restored";
  public static final String PRODUCT_PURGED = "product.purged";

  private final CommentRepository comments;

  public ProductEventsHandler(CommentRepository comments) {
    this.comments = comments;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of(PRODUCT_DELETED, PRODUCT_RESTORED, PRODUCT_PURGED);
  }

  @Override
  public void handle(DomainEvent event) {
    JsonNode p = event.payload();
    UUID productId = uuid(p, "productId");
    if (productId == null) return;
    switch (event.type()) {
      case PRODUCT_DELETED -> {
        Instant at = deletedAt(p);
        if (at == null) at = event.occurredAt();
        comments.softDeleteByProduct(productId, at);
      }
      case PRODUCT_RESTORED -> {
        Instant at = deletedAt(p);
        if (at == null) {
          log.warn("product.restored {} thiếu deletedAt, bỏ qua", event.id());
          return;
        }
        comments.restoreByProduct(productId, at, Instant.now());
      }
      case PRODUCT_PURGED -> comments.purgeByProduct(productId);
      default -> { }
    }
  }

  /** Mốc xóa của sản phẩm, cắt về micro giây như cột timestamptz của PostgreSQL. */
  static Instant deletedAt(JsonNode p) {
    JsonNode v = p.path("deletedAt");
    if (v.isMissingNode() || v.isNull() || v.asString().isBlank()) return null;
    return Instant.parse(v.asString()).truncatedTo(ChronoUnit.MICROS);
  }

  static UUID uuid(JsonNode node, String field) {
    JsonNode v = node.path(field);
    if (v.isMissingNode() || v.isNull() || v.asString().isBlank()) return null;
    return UUID.fromString(v.asString());
  }
}
