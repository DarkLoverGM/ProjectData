package vn.shopnova.customer.customer;

import java.util.LinkedHashMap;
import java.util.Map;

/** Định dạng JSON của customer giống entity TypeORM. */
public final class CustomerViews {

  private CustomerViews() {}

  /**
   * Entity customer như TypeORM trả ra. Khác NestJS: không còn {@code cartItems} (giỏ hàng thuộc
   * cart-service, xem {@code GET /api/customers/me/cart}).
   */
  public static Map<String, Object> full(Customer c) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", c.getId());
    m.put("createdAt", c.getCreatedAt());
    m.put("updatedAt", c.getUpdatedAt());
    m.put("userId", c.getUserId());
    m.put("fullName", c.getFullName());
    m.put("phone", c.getPhone());
    m.put("email", c.getEmail());
    m.put("address", c.getAddress());
    m.put("city", c.getCity());
    m.put("district", c.getDistrict());
    m.put("ward", c.getWard());
    m.put("dateOfBirth", c.getDateOfBirth() == null ? null : c.getDateOfBirth().toString());
    m.put("gender", c.getGender());
    m.put("loyaltyPoints", c.getLoyaltyPoints());
    return m;
  }
}
