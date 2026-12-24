package vn.shopnova.auth.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;
import org.springframework.data.domain.Persistable;
import vn.shopnova.auth.user.User;

/** Refresh token đã cấp; id = jti trong JWT, chỉ lưu SHA-256 của token. */
@Entity
@Table(name = "refresh_tokens", indexes = @Index(columnList = "userId"))
public class RefreshToken implements Persistable<UUID> {

  @Id private UUID id;

  @CreationTimestamp
  @Column(nullable = false, updatable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  @UpdateTimestamp
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant updatedAt;

  @Column(nullable = false)
  private UUID userId;

  /** Chỉ để tạo khóa ngoại ON DELETE CASCADE như TypeORM. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "userId", insertable = false, updatable = false)
  @OnDelete(action = OnDeleteAction.CASCADE)
  private User user;

  /** sha256 hex của refresh token */
  @Column(nullable = false, length = 64)
  private String tokenHash;

  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant expiresAt;

  @Column(columnDefinition = "timestamptz")
  private Instant revokedAt;

  @Column(length = 255)
  private String userAgent;

  @jakarta.persistence.Transient private boolean isNew = true;

  protected RefreshToken() {}

  public RefreshToken(UUID id, UUID userId, String tokenHash, Instant expiresAt, String userAgent) {
    this.id = id;
    this.userId = userId;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
    this.userAgent = userAgent;
  }

  @Override
  public UUID getId() { return id; }

  @Override
  public boolean isNew() { return isNew; }

  @jakarta.persistence.PostLoad
  @jakarta.persistence.PostPersist
  void markNotNew() { isNew = false; }

  public UUID getUserId() { return userId; }
  public String getTokenHash() { return tokenHash; }
  public Instant getExpiresAt() { return expiresAt; }
  public Instant getRevokedAt() { return revokedAt; }
  public String getUserAgent() { return userAgent; }
}
