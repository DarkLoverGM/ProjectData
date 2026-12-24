package vn.shopnova.customer.customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Hồ sơ khách hàng, 1-1 với user (userId null = khách mua lẻ do admin tạo). Giỏ hàng KHÔNG nằm ở đây
 * mà ở bảng {@code cart_item} của cart-service.
 */
@Entity
@Table(
    name = "customer",
    indexes = {@Index(columnList = "phone"), @Index(columnList = "email")})
public class Customer {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @CreationTimestamp
  @Column(nullable = false, updatable = false, columnDefinition = "timestamptz")
  private Instant createdAt;

  @UpdateTimestamp
  @Column(nullable = false, columnDefinition = "timestamptz")
  private Instant updatedAt;

  /** Id tài khoản bên auth-service (DB khác → chỉ lưu UUID, không có khóa ngoại). */
  @Column(unique = true)
  private UUID userId;

  @Column(nullable = false, length = 120)
  private String fullName;

  @Column(length = 20)
  private String phone;

  @Column(length = 255)
  private String email;

  @Column(length = 255)
  private String address;

  @Column(length = 100)
  private String city;

  @Column(length = 100)
  private String district;

  @Column(length = 100)
  private String ward;

  @Column
  private LocalDate dateOfBirth;

  /** male | female | other */
  @Column(length = 10)
  private String gender;

  @Column(nullable = false)
  @ColumnDefault("0")
  private int loyaltyPoints;


  public UUID getId() { return id; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public UUID getUserId() { return userId; }
  public void setUserId(UUID userId) { this.userId = userId; }
  public String getFullName() { return fullName; }
  public void setFullName(String fullName) { this.fullName = fullName; }
  public String getPhone() { return phone; }
  public void setPhone(String phone) { this.phone = phone; }
  public String getEmail() { return email; }
  public void setEmail(String email) { this.email = email; }
  public String getAddress() { return address; }
  public void setAddress(String address) { this.address = address; }
  public String getCity() { return city; }
  public void setCity(String city) { this.city = city; }
  public String getDistrict() { return district; }
  public void setDistrict(String district) { this.district = district; }
  public String getWard() { return ward; }
  public void setWard(String ward) { this.ward = ward; }
  public LocalDate getDateOfBirth() { return dateOfBirth; }
  public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
  public String getGender() { return gender; }
  public void setGender(String gender) { this.gender = gender; }
  public int getLoyaltyPoints() { return loyaltyPoints; }
  public void setLoyaltyPoints(int loyaltyPoints) { this.loyaltyPoints = loyaltyPoints; }
}
