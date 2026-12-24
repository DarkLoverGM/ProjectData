package vn.shopnova.category.common;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Cột chung (id, createdAt, updatedAt) như BaseEntity bên NestJS.
 *
 * <p>Quan hệ được "load" (category, shop, owner, user...) không map bằng JPA mà gắn thủ công qua
 * {@link #with}: chúng xuất hiện trong JSON đúng như TypeORM trả về khi có {@code relations}, kể cả
 * khi giá trị là {@code null}; không gắn thì không có trong JSON.
 */
@MappedSuperclass
public abstract class BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  public UUID id;

  @CreationTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false, updatable = false)
  public Instant createdAt;

  @UpdateTimestamp
  @Column(columnDefinition = "timestamptz", nullable = false)
  public Instant updatedAt;

  @Transient @JsonIgnore private final Map<String, Object> relations = new LinkedHashMap<>();

  @JsonAnyGetter
  public Map<String, Object> relationsJson() {
    return relations;
  }

  @SuppressWarnings("unchecked")
  public <T extends BaseEntity> T with(String relation, Object value) {
    relations.put(relation, value);
    return (T) this;
  }

  @JsonIgnore
  public Object relation(String name) {
    return relations.get(name);
  }
}
