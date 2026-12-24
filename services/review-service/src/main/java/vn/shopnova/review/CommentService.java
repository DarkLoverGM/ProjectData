package vn.shopnova.review;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.common.messaging.RealtimePublisher;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.review.client.AuthClient;
import vn.shopnova.review.client.OrderClient;
import vn.shopnova.review.client.ProductClient;

@Service
public class CommentService {

  public static final String STATS_CHANGED_EVENT = "review.stats-changed";

  private final CommentRepository comments;
  private final ProductClient products;
  private final AuthClient identity;
  private final OrderClient orders;
  private final RealtimePublisher realtime;
  private final OutboxEventPublisher outbox;

  public CommentService(
      CommentRepository comments,
      ProductClient products,
      AuthClient identity,
      OrderClient orders,
      RealtimePublisher realtime,
      OutboxEventPublisher outbox) {
    this.comments = comments;
    this.products = products;
    this.identity = identity;
    this.orders = orders;
    this.realtime = realtime;
    this.outbox = outbox;
  }

  @Transactional(readOnly = true)
  public Paginated<Comment> listByProduct(UUID productId, PageQuery query) {
    Page<Comment> page =
        comments.findByProductIdAndDeletedAtIsNull(
            productId, query.pageable(Sort.by(Sort.Direction.DESC, "createdAt")));
    List<Comment> items = new ArrayList<>(page.getContent());
    attachUsers(items);
    return Paginated.of(items, page.getTotalElements(), query);
  }

  /** Gắn {@code user} công khai (không email) từ auth-service, 1 lời gọi batch; lỗi → null. */
  private void attachUsers(List<Comment> items) {
    Map<UUID, Map<String, Object>> users = identity.usersByIds(items.stream().map(c -> c.userId).toList());
    for (Comment c : items) {
      c.with("user", AuthClient.toPublicUser(users.get(c.userId), false));
    }
  }

  @Transactional
  public Comment create(UUID userId, UUID productId, CommentBodies.CreateCommentBody dto) {
    ProductClient.ProductRef product = products.find(productId);
    if (product == null) throw ApiException.notFound("Không tìm thấy sản phẩm");

    if (CommentModeration.containsBannedWords(dto.content())) {
      throw ApiException.badRequest("Nội dung bình luận chứa từ ngữ không phù hợp, vui lòng chỉnh sửa lại");
    }
    UUID parentId = dto.parentId() == null ? null : UUID.fromString(dto.parentId());
    if (parentId != null && comments.findByIdAndProductIdAndDeletedAtIsNull(parentId, productId).isEmpty()) {
      throw ApiException.notFound("Không tìm thấy bình luận cha");
    }

    // Verified Purchase: đã mua và nhận hàng thành công mới được chấm sao (chống dìm hàng)
    boolean hasPurchased = orders.hasPurchased(userId, productId);

    Integer rating = null;
    if (parentId == null && dto.rating() != null) {
      if (userId.equals(product.shopOwnerId())) {
        throw ApiException.forbidden("Chủ gian hàng không thể tự đánh giá sao sản phẩm của chính mình");
      }
      if (!hasPurchased) {
        throw ApiException.forbidden(
            "Chỉ khách hàng đã mua và nhận sản phẩm mới được đánh giá sao (bạn vẫn có thể đặt câu hỏi không cần chọn sao)");
      }
      rating = dto.rating();
    }

    Comment c = new Comment();
    c.productId = productId;
    c.userId = userId;
    c.parentId = parentId;
    c.rating = rating;
    c.isVerifiedPurchase = hasPurchased;
    c.content = dto.content().strip();
    c.images = dto.images() == null ? new ArrayList<>() : new ArrayList<>(dto.images());
    comments.saveAndFlush(c);

    recalculateProductRating(productId);
    attachUsers(List.of(c));
    realtime.toProduct(productId.toString(), "comment:new", c);
    return c;
  }

  @Transactional
  public Comment update(AuthUser user, UUID commentId, CommentBodies.UpdateCommentBody dto) {
    Comment comment =
        comments.findByIdAndDeletedAtIsNull(commentId)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy bình luận"));
    if (!comment.userId.toString().equals(user.id()) && !Roles.ADMIN.equals(user.role())) {
      throw ApiException.forbidden("Không có quyền sửa bình luận này");
    }
    if (dto.content() != null) comment.content = dto.content().strip();
    if (dto.rating() != null) comment.rating = dto.rating().orElse(null);
    comments.saveAndFlush(comment);

    recalculateProductRating(comment.productId);
    attachUsers(List.of(comment));
    realtime.toProduct(comment.productId.toString(), "comment:updated", comment);
    return comment;
  }

  /** Xóa mềm bình luận kèm toàn bộ reply con cháu (cùng mốc deletedAt), tính lại điểm. */
  @Transactional
  public Map<String, Object> remove(AuthUser user, UUID commentId) {
    Comment comment =
        comments.findByIdAndDeletedAtIsNull(commentId)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy bình luận"));
    if (!comment.userId.toString().equals(user.id()) && !user.isAdminOrStaff()) {
      throw ApiException.forbidden("Không có quyền xóa bình luận này");
    }
    UUID productId = comment.productId;
    List<UUID> ids = CommentTree.subtreeIds(commentId, comments.findTreeNodes(productId));
    comments.softDeleteAll(ids, Instant.now().truncatedTo(ChronoUnit.MICROS));
    recalculateProductRating(productId);

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("productId", productId.toString());
    payload.put("commentId", commentId.toString());
    realtime.toProduct(productId.toString(), "comment:deleted", payload);
    return Map.of("success", true);
  }

  /**
   * ratingAvg (làm tròn 1 chữ số) và reviewCount từ các bình luận có sao chưa xóa, tính ngay trong review_db;
   * phát {@code review.stats-changed} (outbox, cùng transaction) để product-service cập nhật sản phẩm.
   */
  private void recalculateProductRating(UUID productId) {
    CommentRepository.RatingStats stats = comments.ratingStats(productId);
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("productId", productId.toString());
    payload.put("ratingAvg", roundRating(stats.getAvg()));
    payload.put("reviewCount", stats.getCnt());
    outbox.publish(STATS_CHANGED_EVENT, payload);
  }

  public static double roundRating(double avg) {
    return Math.round(avg * 10) / 10.0;
  }
}
