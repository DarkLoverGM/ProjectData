package vn.shopnova.complaint;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** DTO của /api/complaints (tương đương dto/complaint.dto.ts). */
public final class ComplaintDtos {
  private ComplaintDtos() {}

  /**
   * URL giống {@code IsUrl({require_tld:false})}: giao thức http/https/ftp không bắt buộc,
   * host chỉ gồm chữ/số/./- (chặn javascript:, data:, khoảng trắng...).
   */
  public static final String URL_REGEX =
      "^(?:(?:https?|ftp)://)?(?:[^\\s:@/]+(?::[^\\s:@/]*)?@)?"
          + "(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)*"
          + "|\\[[0-9A-Fa-f:.]+\\])(?::\\d{1,5})?(?:[/?#]\\S*)?$";

  // Thông báo lỗi viết đầy đủ (kèm tên field) giống class-validator — common-web giữ nguyên message tự viết.
  public record CreateComplaintRequest(
      UUID orderId,
      @NotNull(message = "subject must be a string")
          @Size(min = 3, message = "subject must be longer than or equal to 3 characters")
          @Size(max = 200, message = "subject must be shorter than or equal to 200 characters")
          String subject,
      @NotNull(message = "content must be a string")
          @Size(min = 5, message = "content must be longer than or equal to 5 characters")
          @Size(max = 5000, message = "content must be shorter than or equal to 5000 characters")
          String content,
      @Size(max = 5, message = "evidenceUrls must contain no more than 5 elements")
          List<
                  @NotNull(message = "each value in evidenceUrls must be a URL address")
                  @Pattern(regexp = URL_REGEX, message = "each value in evidenceUrls must be a URL address")
                  String>
              evidenceUrls) {}

  public record ReplyComplaintRequest(
      @NotNull(message = "staffReply must be a string")
          @Size(max = 5000, message = "staffReply must be shorter than or equal to 5000 characters")
          String staffReply,
      @Pattern(
              regexp = "^(open|in_progress|resolved|rejected)$",
              message = "status must be one of the following values: open, in_progress, resolved, rejected")
          String status) {}
}
