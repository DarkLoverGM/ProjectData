package vn.shopnova.chat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

  /** Hội thoại giữa 2 người, bất kể ai là người mua. */
  @Query(
      "select c from Conversation c where (c.buyerId = :a and c.sellerId = :b)"
          + " or (c.buyerId = :b and c.sellerId = :a) order by c.createdAt asc")
  List<Conversation> findBetween(@Param("a") UUID a, @Param("b") UUID b);

  default Optional<Conversation> findOneBetween(UUID a, UUID b) {
    return findBetween(a, b).stream().findFirst();
  }

  /** Sắp xếp như NestJS: lastMessageAt DESC (NULL đứng đầu như mặc định Postgres), rồi createdAt DESC. */
  @Query(
      "select c from Conversation c where c.buyerId = :u or c.sellerId = :u"
          + " order by c.lastMessageAt desc, c.createdAt desc")
  List<Conversation> findMine(@Param("u") UUID userId);
}
