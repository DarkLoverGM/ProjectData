package vn.shopnova.product.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Một dòng của đặt chỗ: sản phẩm + số lượng đã trừ kho. (Entity chỉ để Hibernate tạo bảng; đọc/ghi
 * bằng SQL trong {@link StockService}.)
 */
@Entity
@Table(
    name = "stock_reservation_item",
    indexes = @Index(name = "idx_stock_reservation_item_res", columnList = "reservationId"))
public class StockReservationItem {

  @Id public UUID id;

  @Column(nullable = false)
  public UUID reservationId;

  /** products.id (không FK: sản phẩm có thể bị xóa vĩnh viễn sau đó) */
  @Column(nullable = false)
  public UUID productId;

  @Column(nullable = false)
  public int quantity;
}
