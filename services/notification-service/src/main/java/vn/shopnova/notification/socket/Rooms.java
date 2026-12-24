package vn.shopnova.notification.socket;

/** Tên phòng Socket.IO — giống realtime.gateway.ts. */
public final class Rooms {
  private Rooms() {}

  public static final String ADMIN_NOC = "admin:noc";

  public static String user(String userId) {
    return "user:" + userId;
  }

  public static String product(String productId) {
    return "product:" + productId;
  }

  /**
   * Phòng đích của một thông điệp Pub/Sub {@code {"target","id","event","data"}};
   * null nếu target không hợp lệ hoặc thiếu id.
   */
  public static String forTarget(String target, String id) {
    if (target == null) return null;
    return switch (target) {
      case "admins" -> ADMIN_NOC;
      case "user" -> id == null || id.isBlank() ? null : user(id);
      case "product" -> id == null || id.isBlank() ? null : product(id);
      default -> null;
    };
  }
}
