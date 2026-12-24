package vn.shopnova.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Tin nhắn trong hội thoại. {@code conversationId} là khóa ngoại thật (cùng DB, xóa theo hội thoại). */
@Entity
@Table(
    name = "chat_messages",
    indexes = @Index(name = "idx_chat_message_conversation_created", columnList = "conversationId, createdAt"))
public class ChatMessage {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false)
  private UUID conversationId;

  /** Chỉ để Hibernate sinh khóa ngoại ON DELETE CASCADE tới conversations. */
  @jakarta.persistence.ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
  @jakarta.persistence.JoinColumn(name = "conversationId", insertable = false, updatable = false)
  @OnDelete(action = OnDeleteAction.CASCADE)
  private Conversation conversation;

  @Column(nullable = false)
  private UUID senderId;

  @Column(nullable = false, columnDefinition = "text")
  private String content;

  @Column
  private UUID productId;

  @Column(nullable = false)
  private boolean isRead = false;

  @CreationTimestamp
  @Column(nullable = false, updatable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  public UUID getId() { return id; }
  public UUID getConversationId() { return conversationId; }
  public void setConversationId(UUID conversationId) { this.conversationId = conversationId; }
  public UUID getSenderId() { return senderId; }
  public void setSenderId(UUID senderId) { this.senderId = senderId; }
  public String getContent() { return content; }
  public void setContent(String content) { this.content = content; }
  public UUID getProductId() { return productId; }
  public void setProductId(UUID productId) { this.productId = productId; }
  public boolean isRead() { return isRead; }
  public void setRead(boolean read) { isRead = read; }
  public Instant getCreatedAt() { return createdAt; }
}
