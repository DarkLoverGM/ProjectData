package vn.shopnova.shop;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

  Optional<Shop> findByOwnerId(UUID ownerId);

  Optional<Shop> findBySlug(String slug);

  boolean existsBySlug(String slug);

  List<Shop> findByStatus(String status, Sort sort);

  List<Shop> findByIdIn(Collection<UUID> ids);
}
