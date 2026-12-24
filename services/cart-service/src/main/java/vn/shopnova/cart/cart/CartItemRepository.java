package vn.shopnova.cart.cart;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CartItemRepository extends JpaRepository<CartItemEntity, UUID> {

  /** Giỏ hàng theo đúng thứ tự thêm vào. */
  List<CartItemEntity> findByUserIdOrderByCreatedAtAscIdAsc(UUID userId);

  @Modifying
  @Query("delete from CartItemEntity c where c.userId = :userId")
  int deleteAllOfUser(@Param("userId") UUID userId);
}
