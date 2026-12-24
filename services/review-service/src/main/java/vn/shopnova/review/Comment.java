package vn.shopnova.review;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.shopnova.review.common.SoftDeletableEntity;

/** Đánh giá & bình luận nhiều cấp. Quan hệ JSON: {@code user} (UserDto công khai). */
@Entity
@Table(
    name = "comment",
    indexes = {
      @Index(name = "idx_comment_product_created", columnList = "productId, createdAt"),
      @Index(name = "idx_comment_parent", columnList = "parentId")
    })
public class Comment extends SoftDeletableEntity {

  @Column(nullable = false)
  public UUID productId;

  /** user.id ở auth-service (không có FK thật) */
  @Column(nullable = false)
  public UUID userId;

  @Column
  public UUID parentId;

  /** 1-5 sao (null nếu là trả lời / hỏi đáp) */
  @Column
  public Integer rating;

  @Column(nullable = false)
  public boolean isVerifiedPurchase = false;

  @Column(columnDefinition = "text", nullable = false)
  public String content;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(columnDefinition = "text[]", nullable = false)
  public List<String> images = new ArrayList<>();
}
