package vn.shopnova.coupon.coupon;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserCouponRepository extends JpaRepository<UserCoupon, UUID> {

  List<UserCoupon> findByUserId(UUID userId);

  Optional<UserCoupon> findByUserIdAndCouponId(UUID userId, UUID couponId);

  /** INSERT ... ON CONFLICT DO NOTHING (lưu lại mã đã lưu thì không lỗi). */
  @Modifying
  @Query(
      value =
          "INSERT INTO user_coupon (id, \"createdAt\", \"updatedAt\", \"userId\", \"couponId\") "
              + "VALUES (gen_random_uuid(), now(), now(), :userId, :couponId) "
              + "ON CONFLICT (\"userId\", \"couponId\") DO NOTHING",
      nativeQuery = true)
  int insertIgnore(@Param("userId") UUID userId, @Param("couponId") UUID couponId);

  @Modifying
  @Query("delete from UserCoupon u where u.userId = :userId and u.couponId = :couponId")
  int deleteByUserIdAndCouponId(@Param("userId") UUID userId, @Param("couponId") UUID couponId);
}
