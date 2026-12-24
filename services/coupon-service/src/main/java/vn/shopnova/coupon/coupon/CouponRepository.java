package vn.shopnova.coupon.coupon;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Truy vấn "bình thường" lọc {@code deletedAt IS NULL}; các hàm *IncludingDeleted / Trash dùng
 * cho thùng rác và hiển thị lịch sử (giống withDeleted: true bên TypeORM).
 */
public interface CouponRepository extends JpaRepository<Coupon, UUID> {

  @Query("select c from Coupon c where c.deletedAt is null order by c.createdAt desc")
  List<Coupon> findAllActive();

  @Query("select c from Coupon c where c.deletedAt is null and c.isActive = true order by c.createdAt desc")
  List<Coupon> findAllEnabled();

  @Query("select c from Coupon c where c.id = :id and c.deletedAt is null")
  Optional<Coupon> findActiveById(@Param("id") UUID id);

  @Query("select c from Coupon c where c.code = :code and c.deletedAt is null")
  Optional<Coupon> findActiveByCode(@Param("code") String code);

  /** Kể cả bản ghi trong thùng rác (UNIQUE vẫn tính cả mã đã xóa mềm). */
  boolean existsByCode(String code);

  @Query("select c from Coupon c where c.deletedAt is not null order by c.deletedAt desc")
  List<Coupon> findTrash();

  @Query("select c from Coupon c where c.id = :id and c.deletedAt is not null")
  Optional<Coupon> findDeletedById(@Param("id") UUID id);

  /** Kể cả mã đã xóa mềm (lịch sử đơn hàng / kho voucher). */
  @Query("select c from Coupon c where c.id in :ids")
  List<Coupon> findAllIncludingDeleted(@Param("ids") Collection<UUID> ids);

  /** Tăng lượt dùng nếu còn lượt (điều kiện trong câu UPDATE → không vượt usageLimit khi chạy song song). */
  @Modifying
  @Query("update Coupon c set c.usedCount = c.usedCount + 1 where c.id = :id"
      + " and (c.usageLimit is null or c.usedCount < c.usageLimit)")
  int incrementUsedIfAvailable(@Param("id") UUID id);

  /** Tăng lượt dùng không điều kiện (ghi nhận lại lượt của đơn đã tạo thật). */
  @Modifying
  @Query("update Coupon c set c.usedCount = c.usedCount + 1 where c.id = :id")
  int incrementUsed(@Param("id") UUID id);

  @Modifying
  @Query("update Coupon c set c.usedCount = c.usedCount - 1 where c.id = :id and c.usedCount > 0")
  int decrementUsed(@Param("id") UUID id);

  @Modifying
  @Query("delete from UserCoupon u where u.couponId = :id")
  int deleteWalletEntries(@Param("id") UUID id);
}
