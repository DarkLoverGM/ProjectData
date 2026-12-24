package vn.shopnova.brand;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import vn.shopnova.brand.common.SoftDeletableEntity;

@Entity
@Table(
    name = "brand",
    indexes = {
      @Index(name = "uq_brand_name", columnList = "name", unique = true),
      @Index(name = "uq_brand_slug", columnList = "slug", unique = true)
    })
public class Brand extends SoftDeletableEntity {

  @Column(length = 120, nullable = false)
  public String name;

  @Column(length = 150, nullable = false)
  public String slug;

  @Column
  public String logoUrl;

  @Column(columnDefinition = "text")
  public String description;

  @Column
  public String website;

  @Column(nullable = false)
  public boolean isActive = true;
}
