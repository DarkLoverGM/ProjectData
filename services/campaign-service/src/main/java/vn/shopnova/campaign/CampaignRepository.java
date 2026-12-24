package vn.shopnova.campaign;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampaignRepository extends JpaRepository<Campaign, UUID> {

  List<Campaign> findByDeletedAtIsNull(Sort sort);

  List<Campaign> findByIsActiveTrueAndDeletedAtIsNull(Sort sort);

  Optional<Campaign> findByIdAndDeletedAtIsNull(UUID id);

  List<Campaign> findByIdInAndDeletedAtIsNull(Collection<UUID> ids);

  boolean existsBySlug(String slug);

  List<Campaign> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

  Optional<Campaign> findByIdAndDeletedAtIsNotNull(UUID id);
}
