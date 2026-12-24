package vn.shopnova.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Hội thoại 1-1 giữa người mua và người bán (hoặc admin CSKH với sản phẩm của Sàn). */
@Entity
@Table(
    name = "conversations",
    uniqueConstraints = @UniqueConstraint(name = "uq_conversation_buyer_seller", columnNames = {"buyerId", "sellerId"}),
    indexes = @Index(name = "idx_conversation_seller", columnList = "sellerId"))
public class Conversation {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false)
  private UUID buyerId;

  @Column(nullable = false)
  private UUID sellerId;

  @Column
  private UUID shopId;

  @Column
  private UUID productId;

  @Column(columnDefinition = "text")
  private String lastMessageText;

  @Column(columnDefinition = "timestamptz")
  private Instant lastMessageAt;

  @CreationTimestamp
  @Column(nullable = false, updatable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  @UpdateTimestamp
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant updatedAt;

  public UUID getId() { return id; }
  public UUID getBuyerId() { return buyerId; }
  public void setBuyerId(UUID buyerId) { this.buyerId = buyerId; }
  public UUID getSellerId() { return sellerId; }
  public void setSellerId(UUID sellerId) { this.sellerId = sellerId; }
  public UUID getShopId() { return shopId; }
  public void setShopId(UUID shopId) { this.shopId = shopId; }
  public UUID getProductId() { return productId; }
  public void setProductId(UUID productId) { this.productId = productId; }
  public String getLastMessageText() { return lastMessageText; }
  public void setLastMessageText(String lastMessageText) { this.lastMessageText = lastMessageText; }
  public Instant getLastMessageAt() { return lastMessageAt; }
  public void setLastMessageAt(Instant lastMessageAt) { this.lastMessageAt = lastMessageAt; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }

  public boolean isParticipant(UUID userId) {
    return buyerId.equals(userId) || sellerId.equals(userId);
  }
}
