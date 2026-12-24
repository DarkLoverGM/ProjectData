package vn.shopnova.coupon.redemption;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {

  Optional<CouponRedemption> findByReservationId(UUID reservationId);

  /** Khóa dòng (redeem/release/sự kiện cùng reservationId chạy song song không trừ/cộng lượt 2 lần). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from CouponRedemption r where r.reservationId = :reservationId")
  Optional<CouponRedemption> findForUpdate(@Param("reservationId") UUID reservationId);

  /** Lượt dùng còn hiệu lực (reserved/confirmed) của user, mới nhất trước. */
  @Query(
      "select r from CouponRedemption r where r.userId = :userId"
          + " and r.status in (vn.shopnova.coupon.redemption.CouponRedemption.Status.reserved,"
          + " vn.shopnova.coupon.redemption.CouponRedemption.Status.confirmed)"
          + " order by coalesce(r.orderCreatedAt, r.createdAt) desc")
  List<CouponRedemption> findActiveByUser(@Param("userId") UUID userId);

  @Query(
      "select r from CouponRedemption r where r.userId = :userId and r.couponId = :couponId"
          + " and r.status in (vn.shopnova.coupon.redemption.CouponRedemption.Status.reserved,"
          + " vn.shopnova.coupon.redemption.CouponRedemption.Status.confirmed)"
          + " order by coalesce(r.orderCreatedAt, r.createdAt) desc")
  List<CouponRedemption> findActiveByUserAndCoupon(@Param("userId") UUID userId, @Param("couponId") UUID couponId);

  /** reservationId của các lượt reserved quá hạn (saga không hoàn tất và không bù trừ được). */
  @Query(
      "select r.reservationId from CouponRedemption r"
          + " where r.status = vn.shopnova.coupon.redemption.CouponRedemption.Status.reserved"
          + " and r.createdAt <= :cutoff")
  List<UUID> findStaleReserved(@Param("cutoff") Instant cutoff);

  @Modifying
  @Query("delete from CouponRedemption r where r.couponId = :couponId")
  int deleteByCoupon(@Param("couponId") UUID couponId);

  /** Bản ghi "bia mộ": release tới trước redeem (redeem tới sau sẽ bị từ chối). Trùng → bỏ qua. */
  @Modifying
  @Query(
      value =
          "INSERT INTO coupon_redemption (id, \"createdAt\", \"updatedAt\", \"reservationId\", status) "
              + "VALUES (gen_random_uuid(), now(), now(), :reservationId, 'released') "
              + "ON CONFLICT (\"reservationId\") DO NOTHING",
      nativeQuery = true)
  int insertTombstone(@Param("reservationId") UUID reservationId);
}
