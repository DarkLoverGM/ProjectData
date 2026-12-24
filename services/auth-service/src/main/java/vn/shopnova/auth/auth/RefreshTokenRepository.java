package vn.shopnova.auth.auth;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

  @Transactional
  @Modifying
  @Query("update RefreshToken t set t.revokedAt = :now, t.updatedAt = :now where t.id = :id")
  int revoke(@Param("id") UUID id, @Param("now") Instant now);

  @Transactional
  @Modifying
  @Query(
      "update RefreshToken t set t.revokedAt = :now, t.updatedAt = :now"
          + " where t.tokenHash = :hash and t.revokedAt is null")
  int revokeByHash(@Param("hash") String hash, @Param("now") Instant now);

  @Transactional
  @Modifying
  @Query(
      "update RefreshToken t set t.revokedAt = :now, t.updatedAt = :now"
          + " where t.userId = :userId and t.revokedAt is null")
  int revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
