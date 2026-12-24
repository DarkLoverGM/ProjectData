package vn.shopnova.campaign;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CampaignProductRepository extends JpaRepository<CampaignProduct, UUID> {

  List<CampaignProduct> findByCampaignIdIn(Collection<UUID> campaignIds);

  long countByCampaignIdAndStatus(UUID campaignId, String status);

  boolean existsByCampaignIdAndProductId(UUID campaignId, UUID productId);

  /** Xóa mềm sản phẩm: trả lại slot (pending/approved → rejected). */
  @Modifying
  @Query(
      value = "UPDATE campaign_product SET status = 'rejected', \"updatedAt\" = now()"
          + " WHERE \"productId\" = :productId AND status IN ('pending', 'approved')",
      nativeQuery = true)
  int rejectActiveForProduct(@Param("productId") UUID productId);

  /** Sản phẩm bị xóa vĩnh viễn: bỏ luôn các đăng ký của nó. */
  @Modifying
  @Query(value = "DELETE FROM campaign_product WHERE \"productId\" = :productId", nativeQuery = true)
  int deleteByProduct(@Param("productId") UUID productId);
}
