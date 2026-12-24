package vn.shopnova.complaint;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * JSON trả ra giống {@code format(complaint)} bên NestJS: mọi cột + {@code order} (bản ghi đơn,
 * null nếu không có), {@code user} (kèm email; vắng mặt nếu user không còn), {@code handledBy}.
 */
public record ComplaintView(
    UUID id,
    Instant createdAt,
    Instant updatedAt,
    UUID userId,
    UUID orderId,
    JsonNode order,
    String subject,
    String content,
    List<String> evidenceUrls,
    String status,
    UUID handledById,
    String staffReply,
    Instant repliedAt,
    @JsonInclude(JsonInclude.Include.NON_NULL) JsonNode user,
    JsonNode handledBy) {

  public static ComplaintView of(Complaint c, JsonNode order, JsonNode user, JsonNode handledBy) {
    return new ComplaintView(
        c.getId(),
        c.getCreatedAt(),
        c.getUpdatedAt(),
        c.getUserId(),
        c.getOrderId(),
        order,
        c.getSubject(),
        c.getContent(),
        c.getEvidenceUrls() == null ? List.of() : c.getEvidenceUrls(),
        c.getStatus(),
        c.getHandledById(),
        c.getStaffReply(),
        c.getRepliedAt(),
        user,
        handledBy);
  }
}
