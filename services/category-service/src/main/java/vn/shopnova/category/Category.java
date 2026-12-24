package vn.shopnova.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.shopnova.category.common.SoftDeletableEntity;

/** Danh mục sản phẩm (cây nhiều cấp). JSON trả ra qua {@link CategoryDto} / {@link CategoryTreeDto}. */
@Entity
@Table(name = "category", indexes = @Index(name = "uq_category_slug", columnList = "slug", unique = true))
public class Category extends SoftDeletableEntity {

  @Column(length = 120, nullable = false)
  public String name;

  @Column(length = 150, nullable = false)
  public String slug;

  @Column(columnDefinition = "text")
  public String description;

  @Column
  public String imageUrl;

  /** FK -> category.id (ON DELETE SET NULL, tạo trong SchemaInitializer) */
  @Column
  public UUID parentId;

  @Column(nullable = false)
  public boolean isActive = true;

  @Column(nullable = false)
  public int sortOrder = 0;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb", nullable = false)
  public List<SpecField> specFields = new ArrayList<>();

}
