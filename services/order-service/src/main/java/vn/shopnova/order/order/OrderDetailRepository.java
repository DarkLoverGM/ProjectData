package vn.shopnova.order.order;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderDetailRepository extends JpaRepository<OrderDetail, UUID> {

  List<OrderDetail> findByOrderIdInOrderByCreatedAtAsc(Collection<UUID> orderIds);

  List<OrderDetail> findByOrderIdOrderByCreatedAtAsc(UUID orderId);
}
