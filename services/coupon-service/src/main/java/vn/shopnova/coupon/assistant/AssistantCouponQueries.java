package vn.shopnova.coupon.assistant;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.shopnova.coupon.coupon.Coupon;

/** Truy vấn riêng của trợ lý AI trên bảng coupon. */
public interface AssistantCouponQueries extends Repository<Coupon, UUID> {

  /** Mã đang hiệu lực (bật, trong thời hạn, còn lượt), mức giảm cao trước — như activeCoupons() bên NestJS. */
  @Query(
      "select c from Coupon c where c.deletedAt is null and c.isActive = true"
          + " and (c.startDate is null or c.startDate <= :now) and (c.endDate is null or c.endDate >= :now)"
          + " and (c.usageLimit is null or c.usedCount < c.usageLimit) order by c.discountValue desc")
  List<Coupon> findActive(@Param("now") Instant now, Pageable page);
}
