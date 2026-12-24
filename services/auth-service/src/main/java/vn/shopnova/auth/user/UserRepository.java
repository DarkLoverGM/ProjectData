package vn.shopnova.auth.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

  @Query("select u from User u where lower(u.email) = lower(:email)")
  Optional<User> findByEmailIgnoreCase(@Param("email") String email);

  Optional<User> findByUsername(String username);

  Optional<User> findByFirebaseUid(String firebaseUid);

  /** Đăng nhập bằng email (không phân biệt hoa thường) hoặc username (đã lower-case). */
  @Query("select u from User u where lower(u.email) = :identifier or u.username = :identifier")
  List<User> findByIdentifier(@Param("identifier") String identifier);

  Optional<User> findFirstByRoleOrderByCreatedAtAsc(String role);

  List<User> findByIdIn(Collection<UUID> ids);

  Page<User> findAllBy(Pageable pageable);
}
