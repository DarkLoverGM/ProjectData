package vn.shopnova.campaign;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import vn.shopnova.campaign.common.BaseEntity;

/**
 * Đăng ký sản phẩm vào sự kiện. {@code productId} / {@code shopId} chỉ là UUID tham chiếu sang
 * product-service / shop-service (không có khóa ngoại). Quan hệ JSON: {@code product}, {@code shop}, {@code campaign}.
 */
@Entity
@Table(
    name = "campaign_product",
    indexes = {
      @Index(name = "uq_campaign_product", columnList = "campaignId, productId", unique = true),
      @Index(name = "idx_campaign_product_product", columnList = "productId")
    })
public class CampaignProduct extends BaseEntity {

  public static final String PENDING = "pending";
  public static final String APPROVED = "approved";
  public static final String REJECTED = "rejected";

  @Column(nullable = false)
  public UUID campaignId;

  @Column(nullable = false)
  public UUID productId;

  @Column
  public UUID shopId;

  @Column(precision = 12, scale = 2, nullable = false)
  public BigDecimal campaignPrice;

  @Column(length = 20, nullable = false)
  public String status = PENDING;
}
