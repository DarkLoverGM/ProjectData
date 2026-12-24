package vn.shopnova.auth.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Tài khoản đăng nhập (bảng {@code users}; bản NestJS tên {@code user}). */
@Entity
@Table(name = "users")
public class User {

  public static final String PROVIDER_LOCAL = "local";
  public static final String PROVIDER_GOOGLE = "google";
  public static final String PROVIDER_FACEBOOK = "facebook";
  public static final String PROVIDER_OTHER = "other";

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(nullable = false, updatable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  @UpdateTimestamp
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant updatedAt;

  @Column(nullable = false, unique = true, length = 255)
  private String email;

  @Column(nullable = false, unique = true, length = 50)
  private String username;

  @Column(nullable = false, length = 100)
  private String displayName;

  /** null với tài khoản chỉ đăng nhập qua Firebase/OAuth2 */
  @Column
  private String passwordHash;

  /** admin | staff | shipper | seller | customer */
  @Column(nullable = false, length = 20)
  private String role = "customer";

  /** local | google | facebook | other */
  @Column(nullable = false, length = 20)
  private String provider = PROVIDER_LOCAL;

  @Column(unique = true)
  private String firebaseUid;

  @Column
  private String avatarUrl;

  @Column(nullable = false)
  private boolean isActive = true;

  public UUID getId() { return id; }
  public void setId(UUID id) { this.id = id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public String getEmail() { return email; }
  public void setEmail(String email) { this.email = email; }
  public String getUsername() { return username; }
  public void setUsername(String username) { this.username = username; }
  public String getDisplayName() { return displayName; }
  public void setDisplayName(String displayName) { this.displayName = displayName; }
  public String getPasswordHash() { return passwordHash; }
  public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
  public String getRole() { return role; }
  public void setRole(String role) { this.role = role; }
  public String getProvider() { return provider; }
  public void setProvider(String provider) { this.provider = provider; }
  public String getFirebaseUid() { return firebaseUid; }
  public void setFirebaseUid(String firebaseUid) { this.firebaseUid = firebaseUid; }
  public String getAvatarUrl() { return avatarUrl; }
  public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
  public boolean isActive() { return isActive; }
  public void setActive(boolean active) { isActive = active; }
}
