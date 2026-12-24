package vn.shopnova.complaint.common;

import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** Chuyển {@code UserDto} của auth/order sang đúng hình dạng NestJS trả ra. */
public final class UserViews {
  private UserViews() {}

  /** toPublicUser(user, includePrivate): bỏ passwordHash, firebaseUid; email chỉ khi includePrivate. */
  public static ObjectNode publicUser(JsonNode user, boolean includePrivate) {
    if (user == null || !user.isObject()) return null;
    ObjectNode copy = ((ObjectNode) user).deepCopy();
    copy.remove(List.of("passwordHash", "firebaseUid"));
    if (!includePrivate) copy.remove("email");
    return copy;
  }

  /**
   * Bản ghi đơn hàng như quan hệ {@code order} TypeORM (chỉ cột, không kèm quan hệ):
   * bỏ các field là object/mảng (orderDetails, customer, coupon, ...).
   */
  public static ObjectNode orderColumns(JsonNode order) {
    if (order == null || !order.isObject()) return null;
    ObjectNode out = JsonNodeFactory.instance.objectNode();
    for (var e : order.properties()) {
      JsonNode v = e.getValue();
      if (v.isObject() || v.isArray()) continue;
      out.set(e.getKey(), v);
    }
    return out;
  }
}
