package vn.shopnova.chat;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

  /** Số tin chưa đọc (do đối phương gửi) theo từng hội thoại — 1 truy vấn cho cả danh sách. */
  @Query(
      "select m.conversationId, count(m) from ChatMessage m where m.conversationId in :ids"
          + " and m.senderId <> :u and m.isRead = false group by m.conversationId")
  List<Object[]> countUnreadByConversation(@Param("ids") Collection<UUID> ids, @Param("u") UUID userId);

  @Query(
      "select count(m) from ChatMessage m where m.senderId <> :u and m.isRead = false and m.conversationId in"
          + " (select c.id from Conversation c where c.buyerId = :u or c.sellerId = :u)")
  long countUnreadForUser(@Param("u") UUID userId);

  @Modifying
  @Transactional
  @Query(
      "update ChatMessage m set m.isRead = true where m.conversationId = :cid"
          + " and m.senderId <> :u and m.isRead = false")
  int markRead(@Param("cid") UUID conversationId, @Param("u") UUID userId);

  List<ChatMessage> findByConversationId(UUID conversationId, Pageable pageable);
}
