package vn.shopnova.campaign;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import vn.shopnova.campaign.common.SoftDeletableEntity;

/** Sự kiện khuyến mãi của Sàn. Quan hệ JSON: {@code campaignProducts}. */
@Entity
@Table(name = "campaign", indexes = @Index(name = "uq_campaign_slug", columnList = "slug", unique = true))
public class Campaign extends SoftDeletableEntity {

  @Column(length = 160, nullable = false)
  public String name;

  @Column(length = 180, nullable = false)
  public String slug;

  @Column
  public String bannerUrl;

  @Column(columnDefinition = "text")
  public String description;

  @Column(columnDefinition = "timestamptz", nullable = false)
  public Instant startDate;

  @Column(columnDefinition = "timestamptz", nullable = false)
  public Instant endDate;

  /** Mức giảm tối thiểu (%) để Shop được đăng ký */
  @Column(nullable = false)
  public int minDiscountPercent = 5;

  @Column(nullable = false)
  public int maxSlots = 20;

  @Column(nullable = false)
  public boolean isActive = true;
}
