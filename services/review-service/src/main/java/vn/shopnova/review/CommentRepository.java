package vn.shopnova.review;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

  Page<Comment> findByProductIdAndDeletedAtIsNull(UUID productId, Pageable pageable);

  Optional<Comment> findByIdAndDeletedAtIsNull(UUID id);

  Optional<Comment> findByIdAndProductIdAndDeletedAtIsNull(UUID id, UUID productId);

  /** (id, parentId) mọi bình luận của sản phẩm (kể cả đã xóa) — để tìm reply con cháu. */
  @Query("select c.id as id, c.parentId as parentId from Comment c where c.productId = :productId")
  List<CommentTree.Node> findTreeNodes(@Param("productId") UUID productId);

  @Modifying
  @Query(
      "update Comment c set c.deletedAt = :at, c.updatedAt = :at"
          + " where c.id in :ids and c.deletedAt is null")
  int softDeleteAll(@Param("ids") Collection<UUID> ids, @Param("at") Instant at);

  @Modifying
  @Query(
      "update Comment c set c.deletedAt = :at, c.updatedAt = :at"
          + " where c.productId = :productId and c.deletedAt is null")
  int softDeleteByProduct(@Param("productId") UUID productId, @Param("at") Instant at);

  @Modifying
  @Query(
      "update Comment c set c.deletedAt = null, c.updatedAt = :now"
          + " where c.productId = :productId and c.deletedAt = :at")
  int restoreByProduct(
      @Param("productId") UUID productId, @Param("at") Instant at, @Param("now") Instant now);

  /** Sản phẩm bị xóa vĩnh viễn: xóa hẳn mọi bình luận của nó. */
  @Modifying
  @Query(value = "DELETE FROM comment WHERE \"productId\" = :productId", nativeQuery = true)
  int purgeByProduct(@Param("productId") UUID productId);

  @Query(
      value = "SELECT COUNT(rating) AS cnt, COALESCE(AVG(rating), 0) AS avg FROM comment"
          + " WHERE \"productId\" = :productId AND rating IS NOT NULL AND \"deletedAt\" IS NULL",
      nativeQuery = true)
  RatingStats ratingStats(@Param("productId") UUID productId);

  interface RatingStats {
    long getCnt();

    double getAvg();
  }
}
