package vn.shopnova.category;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

  List<Category> findByDeletedAtIsNull(Sort sort);

  List<Category> findByIsActiveTrueAndDeletedAtIsNull(Sort sort);

  Optional<Category> findByIdAndDeletedAtIsNull(UUID id);

  Optional<Category> findBySlugAndDeletedAtIsNull(String slug);

  List<Category> findByIdInAndDeletedAtIsNull(Collection<UUID> ids);

  List<Category> findByParentIdInAndDeletedAtIsNull(Collection<UUID> parentIds);

  long countByParentIdAndDeletedAtIsNull(UUID parentId);

  boolean existsBySlug(String slug);

  List<Category> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

  Optional<Category> findByIdAndDeletedAtIsNotNull(UUID id);
}
