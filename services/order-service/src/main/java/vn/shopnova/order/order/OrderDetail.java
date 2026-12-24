package vn.shopnova.order.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Dòng đơn hàng — snapshot tên/ảnh/đơn giá sản phẩm lúc đặt (productId là UUID bên product-service). */
@Entity
@Table(
    name = "order_detail",
    indexes = {
      @Index(name = "idx_order_detail_order", columnList = "orderId"),
      @Index(name = "idx_order_detail_product", columnList = "productId")
    })
public class OrderDetail {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  private Instant updatedAt;

  @Column(nullable = false)
  private UUID orderId;

  private UUID productId;

  @Column(length = 200, nullable = false)
  private String productName;

  @Column(columnDefinition = "varchar")
  private String productImage;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal unitPrice;

  @Column(nullable = false)
  private int quantity;

  @Column(precision = 12, scale = 2, nullable = false)
  private BigDecimal totalPrice;

  public OrderDetail() {}

  public OrderDetail(UUID orderId, UUID productId, String productName, String productImage,
      BigDecimal unitPrice, int quantity, BigDecimal totalPrice) {
    this.orderId = orderId;
    this.productId = productId;
    this.productName = productName;
    this.productImage = productImage;
    this.unitPrice = unitPrice;
    this.quantity = quantity;
    this.totalPrice = totalPrice;
  }

  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public UUID getOrderId() { return orderId; }
  public UUID getProductId() { return productId; }
  public String getProductName() { return productName; }
  public String getProductImage() { return productImage; }
  public BigDecimal getUnitPrice() { return unitPrice; }
  public int getQuantity() { return quantity; }
  public BigDecimal getTotalPrice() { return totalPrice; }
}
