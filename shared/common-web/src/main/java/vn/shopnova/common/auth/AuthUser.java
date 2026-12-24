package vn.shopnova.common.auth;

/** Người dùng hiện tại, lấy từ access token (tương đương AuthUser bên NestJS). */
public record AuthUser(String id, String username, String role) {

  public boolean hasRole(String... roles) {
    for (String r : roles) {
      if (r.equals(role)) return true;
    }
    return false;
  }

  public boolean isAdminOrStaff() {
    return hasRole(Roles.ADMIN, Roles.STAFF);
  }
}
