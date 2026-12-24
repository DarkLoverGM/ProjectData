package vn.shopnova.brand;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrandRepository extends JpaRepository<Brand, UUID> {

  List<Brand> findByDeletedAtIsNull(Sort sort);

  List<Brand> findByIsActiveTrueAndDeletedAtIsNull(Sort sort);

  Optional<Brand> findByIdAndDeletedAtIsNull(UUID id);

  Optional<Brand> findBySlugAndDeletedAtIsNull(String slug);

  List<Brand> findByIdInAndDeletedAtIsNull(Collection<UUID> ids);

  boolean existsByName(String name);

  boolean existsBySlug(String slug);

  List<Brand> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

  Optional<Brand> findByIdAndDeletedAtIsNotNull(UUID id);
}
