package vn.shopnova.auth.user;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Định dạng JSON của user giống bản NestJS. Dùng Map để giữ đúng việc có/không có key
 * (vd. {@code customer} chỉ xuất hiện khi NestJS load relation).
 */
public final class UserViews {

  private UserViews() {}

  /**
   * Tương đương {@code toPublicUser(user, true)}: bỏ passwordHash + firebaseUid, giữ email.
   *
   * @param withCustomer true = thêm key {@code customer} (giá trị có thể null)
   * @param customer hồ sơ lấy từ customer-service (JSON), null nếu chưa có / service lỗi
   */
  public static Map<String, Object> publicUser(
      User u, boolean withCustomer, Map<String, Object> customer) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", u.getId());
    m.put("createdAt", u.getCreatedAt());
    m.put("updatedAt", u.getUpdatedAt());
    m.put("username", u.getUsername());
    m.put("displayName", u.getDisplayName());
    m.put("role", u.getRole());
    m.put("provider", u.getProvider());
    m.put("avatarUrl", u.getAvatarUrl());
    m.put("isActive", u.isActive());
    if (withCustomer) m.put("customer", customer);
    m.put("email", u.getEmail());
    return m;
  }

  /** Entity user đầy đủ (trừ passwordHash) — dùng cho relation {@code customer.user} và UserDto nội bộ. */
  public static Map<String, Object> entity(User u) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", u.getId());
    m.put("createdAt", u.getCreatedAt());
    m.put("updatedAt", u.getUpdatedAt());
    m.put("email", u.getEmail());
    m.put("username", u.getUsername());
    m.put("displayName", u.getDisplayName());
    m.put("role", u.getRole());
    m.put("provider", u.getProvider());
    m.put("firebaseUid", u.getFirebaseUid());
    m.put("avatarUrl", u.getAvatarUrl());
    m.put("isActive", u.isActive());
    return m;
  }
}
