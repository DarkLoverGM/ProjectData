package vn.shopnova.cart.cart;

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
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Một dòng giỏ hàng (bảng {@code cart_item}) — thay cho cột jsonb {@code customer.cartItems} của NestJS.
 * {@code userId}/{@code productId} chỉ là UUID tham chiếu sang auth-service / product-service (không có
 * khóa ngoại). Thứ tự dòng trong giỏ = thứ tự {@code createdAt} (do service gán, tăng dần), tương đương
 * thứ tự phần tử trong mảng jsonb.
 */
@Entity
@Table(
    name = "cart_item",
    uniqueConstraints = @UniqueConstraint(columnNames = {"userId", "productId"}),
    indexes = @Index(columnList = "userId, createdAt"))
public class CartItemEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false)
  private UUID userId;

  @Column(nullable = false)
  private UUID productId;

  @Column(nullable = false)
  private int quantity;

  /** Gán trong CartService (không dùng @CreationTimestamp) để giữ đúng thứ tự trong giỏ. */
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  @UpdateTimestamp
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant updatedAt;

  protected CartItemEntity() {}

  public CartItemEntity(UUID userId, UUID productId, int quantity, Instant createdAt) {
    this.userId = userId;
    this.productId = productId;
    this.quantity = quantity;
    this.createdAt = createdAt;
  }

  public UUID getId() { return id; }
  public UUID getUserId() { return userId; }
  public UUID getProductId() { return productId; }
  public int getQuantity() { return quantity; }
  public void setQuantity(int quantity) { this.quantity = quantity; }
  public Instant getCreatedAt() { return createdAt; }
  public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }

  public CartItem toItem() {
    return new CartItem(productId.toString(), quantity);
  }
}
