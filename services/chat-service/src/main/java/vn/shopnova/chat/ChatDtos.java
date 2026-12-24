package vn.shopnova.chat;

import java.util.UUID;

/** DTO của /api/chat (tương đương dto/chat.dto.ts). Sai định dạng UUID → 400 khi đọc JSON. */
public final class ChatDtos {
  private ChatDtos() {}

  public record StartConversationRequest(UUID sellerId, UUID shopId, UUID productId) {}

  /** {@code content} được kiểm tra thủ công trong service để giữ đúng thông báo lỗi tiếng Việt. */
  public record SendMessageRequest(String content, UUID productId) {}
}
