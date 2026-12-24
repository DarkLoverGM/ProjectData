package vn.shopnova.complaint;

import java.util.List;

/** Giá trị cột {@code complaint.status} (giống enum ComplaintStatus bên NestJS). */
public final class ComplaintStatus {
  private ComplaintStatus() {}

  public static final String OPEN = "open";
  public static final String IN_PROGRESS = "in_progress";
  public static final String RESOLVED = "resolved";
  public static final String REJECTED = "rejected";

  public static final List<String> ALL = List.of(OPEN, IN_PROGRESS, RESOLVED, REJECTED);

  /** Thông báo lỗi giống IsEnum của class-validator. */
  public static String invalidMessage(String field) {
    return field + " must be one of the following values: " + String.join(", ", ALL);
  }

  public static boolean isValid(String s) {
    return ALL.contains(s);
  }
}
