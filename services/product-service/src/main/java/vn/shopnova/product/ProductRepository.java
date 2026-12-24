package vn.shopnova.product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, UUID> {

  Optional<Product> findByIdAndDeletedAtIsNull(UUID id);

  Optional<Product> findBySlugAndDeletedAtIsNull(String slug);

  List<Product> findByIdInAndDeletedAtIsNull(Collection<UUID> ids);

  List<Product> findByShopIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID shopId);

  List<Product> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

  Optional<Product> findByIdAndDeletedAtIsNotNull(UUID id);

  long countByCategoryIdAndDeletedAtIsNull(UUID categoryId);

  long countByBrandIdAndDeletedAtIsNull(UUID brandId);

  long countByDeletedAtIsNull();

  long countByCategoryIdAndBrandIdAndDeletedAtIsNull(UUID categoryId, UUID brandId);

  boolean existsByCategoryId(UUID categoryId);

  boolean existsByBrandId(UUID brandId);

  boolean existsBySku(String sku);

  boolean existsBySlug(String slug);
}
