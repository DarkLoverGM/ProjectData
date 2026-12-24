package vn.shopnova.customer.customer;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

  Optional<Customer> findByUserId(UUID userId);

  List<Customer> findByUserIdIn(Collection<UUID> userIds);

  List<Customer> findByIdIn(Collection<UUID> ids);

  Page<Customer> findAllBy(Pageable pageable);

  /**
   * Tạo hồ sơ cho user nếu chưa có — an toàn khi request {@code by-user} và sự kiện
   * {@code user.registered} chạy song song (unique "userId" + ON CONFLICT DO NOTHING).
   *
   * @return 1 nếu vừa tạo, 0 nếu đã có
   */
  @Modifying
  @Query(
      value =
          "INSERT INTO customer (id, \"createdAt\", \"updatedAt\", \"userId\", \"fullName\", email,"
              + " \"loyaltyPoints\") VALUES (gen_random_uuid(), now(), now(), :userId, :fullName, :email, 0)"
              + " ON CONFLICT (\"userId\") DO NOTHING",
      nativeQuery = true)
  int insertIfAbsent(
      @Param("userId") UUID userId, @Param("fullName") String fullName, @Param("email") String email);

  /** SELECT ... FOR UPDATE: khóa dòng customer khi cộng điểm thưởng. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from Customer c where c.id = :id")
  Optional<Customer> findByIdForUpdate(@Param("id") UUID id);
}
