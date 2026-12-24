package vn.shopnova.complaint;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * Khiếu nại của người dùng. {@code userId}, {@code orderId}, {@code handledById} trỏ sang
 * identity-service / order-service nên chỉ là cột UUID (không có khóa ngoại thật).
 */
@Entity
@Table(
    name = "complaint",
    indexes = {
      @Index(name = "idx_complaint_user_created", columnList = "userId, createdAt"),
      @Index(name = "idx_complaint_order", columnList = "orderId")
    })
public class Complaint {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(nullable = false, updatable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  @UpdateTimestamp
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant updatedAt;

  @Column(nullable = false)
  private UUID userId;

  @Column
  private UUID orderId;

  @Column(nullable = false, length = 200)
  private String subject;

  @Column(nullable = false, columnDefinition = "text")
  private String content;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(nullable = false, columnDefinition = "text[] default '{}'")
  private List<String> evidenceUrls = new ArrayList<>();

  /** open | in_progress | resolved | rejected */
  @Column(nullable = false, length = 20)
  private String status = ComplaintStatus.OPEN;

  @Column
  private UUID handledById;

  @Column(columnDefinition = "text")
  private String staffReply;

  @Column(columnDefinition = "timestamptz")
  private Instant repliedAt;

  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public UUID getUserId() { return userId; }
  public void setUserId(UUID userId) { this.userId = userId; }
  public UUID getOrderId() { return orderId; }
  public void setOrderId(UUID orderId) { this.orderId = orderId; }
  public String getSubject() { return subject; }
  public void setSubject(String subject) { this.subject = subject; }
  public String getContent() { return content; }
  public void setContent(String content) { this.content = content; }
  public List<String> getEvidenceUrls() { return evidenceUrls; }
  public void setEvidenceUrls(List<String> evidenceUrls) { this.evidenceUrls = evidenceUrls; }
  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }
  public UUID getHandledById() { return handledById; }
  public void setHandledById(UUID handledById) { this.handledById = handledById; }
  public String getStaffReply() { return staffReply; }
  public void setStaffReply(String staffReply) { this.staffReply = staffReply; }
  public Instant getRepliedAt() { return repliedAt; }
  public void setRepliedAt(Instant repliedAt) { this.repliedAt = repliedAt; }
}
