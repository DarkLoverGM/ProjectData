package vn.shopnova.order.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.shopnova.order.order.OrderEnums.OrderStatus;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {

  List<OrderEntity> findByUserIdAndIdempotencyKeyOrderByCreatedAtAsc(UUID userId, String key);

  Optional<OrderEntity> findByOrderCode(String orderCode);

  @Query("select o from OrderEntity o where o.userId = :userId and (:status is null or o.status = :status)")
  Page<OrderEntity> findByUser(@Param("userId") UUID userId, @Param("status") OrderStatus status, Pageable p);

  @Query("select o from OrderEntity o where o.shopId = :shopId and (:status is null or o.status = :status)")
  Page<OrderEntity> findByShop(@Param("shopId") UUID shopId, @Param("status") OrderStatus status, Pageable p);

  @Query("select o from OrderEntity o where (:status is null or o.status = :status)")
  Page<OrderEntity> findAllByStatus(@Param("status") OrderStatus status, Pageable p);

  @Query(
      "select o from OrderEntity o where ((o.status = vn.shopnova.order.order.OrderEnums.OrderStatus.confirmed"
          + " and o.shipperId is null) or o.shipperId = :shipperId)"
          + " and (:status is null or o.status = :status)")
  Page<OrderEntity> findForShipper(
      @Param("shipperId") UUID shipperId, @Param("status") OrderStatus status, Pageable p);

  List<OrderEntity> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

  long countByStatus(OrderStatus status);

  @Query("select coalesce(sum(o.totalAmount), 0) from OrderEntity o where o.status <> :cancelled")
  BigDecimal sumRevenue(@Param("cancelled") OrderStatus cancelled);

  @Query(
      "select o.id from OrderEntity o where o.status = vn.shopnova.order.order.OrderEnums.OrderStatus.pending"
          + " and o.updatedAt <= :cutoff")
  List<UUID> findIdlePendingIds(@Param("cutoff") Instant cutoff);

  @Query(
      "select count(o) > 0 from OrderEntity o where o.userId = :userId"
          + " and o.status = vn.shopnova.order.order.OrderEnums.OrderStatus.delivered"
          + " and exists (select 1 from OrderDetail d where d.orderId = o.id and d.productId = :productId)")
  boolean hasDeliveredProduct(@Param("userId") UUID userId, @Param("productId") UUID productId);

  /** Chuyển trạng thái có điều kiện (chống 2 request cùng hủy / cùng nhận đơn). */
  @Modifying
  @Query(
      "update OrderEntity o set o.status = :to, o.updatedAt = :now where o.id = :id and o.status = :from")
  int transition(@Param("id") UUID id, @Param("from") OrderStatus from, @Param("to") OrderStatus to,
      @Param("now") Instant now);

  @Modifying
  @Query(
      "update OrderEntity o set o.status = vn.shopnova.order.order.OrderEnums.OrderStatus.shipping,"
          + " o.shipperId = :shipperId, o.updatedAt = :now where o.id = :id"
          + " and o.status = vn.shopnova.order.order.OrderEnums.OrderStatus.confirmed"
          + " and (o.shipperId is null or o.shipperId = :shipperId)")
  int pickup(@Param("id") UUID id, @Param("shipperId") UUID shipperId, @Param("now") Instant now);

  boolean existsByOrderCode(String orderCode);

  /** Khóa dòng đơn trong transaction (xác nhận giao hàng: chống giải ngân 2 lần). */
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from OrderEntity o where o.id = :id")
  Optional<OrderEntity> findByIdForUpdate(@Param("id") UUID id);
}
