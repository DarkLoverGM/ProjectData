package vn.shopnova.product.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Đặt chỗ tồn kho cho một lần đặt hàng (saga của order-service). id = reservationId do
 * order-service sinh. Trạng thái: reserved → confirmed (order.placed) | released (bù trừ / hết hạn).
 */
@Entity
@Table(name = "stock_reservation", indexes = @Index(name = "idx_stock_reservation_status", columnList = "status, createdAt"))
public class StockReservation {

  public static final String RESERVED = "reserved";
  public static final String CONFIRMED = "confirmed";
  public static final String RELEASED = "released";

  @Id
  public UUID id;

  @Column(length = 20, nullable = false)
  public String status;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  public Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  public Instant updatedAt;
}
