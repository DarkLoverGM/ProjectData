package vn.shopnova.campaign.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;

/** Entity hỗ trợ xóa mềm: truy vấn bình thường luôn lọc {@code deletedAt IS NULL}. */
@MappedSuperclass
public abstract class SoftDeletableEntity extends BaseEntity {

  @Column(columnDefinition = "timestamptz")
  public Instant deletedAt;
}
