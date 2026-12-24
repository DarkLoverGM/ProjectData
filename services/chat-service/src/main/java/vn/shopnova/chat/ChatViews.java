package vn.shopnova.chat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import vn.shopnova.chat.common.UserViews;

/** Hình dạng JSON giống formatConversation / payload tin nhắn của ChatService NestJS. */
public final class ChatViews {
  private ChatViews() {}

  static final List<String> SHOP_FIELDS = List.of("id", "name", "slug", "logoUrl", "ratingAvg");
  static final List<String> PRODUCT_FIELDS =
      List.of("id", "name", "slug", "price", "salePrice", "thumbnailUrl");

  public record ConversationView(
      UUID id,
      UUID buyerId,
      UUID sellerId,
      UUID shopId,
      UUID productId,
      String lastMessageText,
      Instant lastMessageAt,
      Instant createdAt,
      Instant updatedAt,
      long unreadCount,
      JsonNode buyer,
      JsonNode seller,
      JsonNode shop,
      JsonNode product) {}

  public record MessageView(
      UUID id,
      UUID conversationId,
      UUID senderId,
      JsonNode sender,
      String content,
      UUID productId,
      boolean isRead,
      Instant createdAt) {}

  static ConversationView conversation(
      Conversation c, long unread, JsonNode buyer, JsonNode seller, JsonNode shop, JsonNode product) {
    return new ConversationView(
        c.getId(),
        c.getBuyerId(),
        c.getSellerId(),
        c.getShopId(),
        c.getProductId(),
        c.getLastMessageText(),
        c.getLastMessageAt(),
        c.getCreatedAt(),
        c.getUpdatedAt(),
        unread,
        UserViews.chatUser(buyer),
        UserViews.chatUser(seller),
        c.getShopId() == null ? null : UserViews.pick(shop, SHOP_FIELDS),
        c.getProductId() == null ? null : UserViews.pick(product, PRODUCT_FIELDS));
  }

  static MessageView message(ChatMessage m, JsonNode sender) {
    return new MessageView(
        m.getId(),
        m.getConversationId(),
        m.getSenderId(),
        UserViews.chatUser(sender),
        m.getContent(),
        m.getProductId(),
        m.isRead(),
        m.getCreatedAt());
  }

  /** {@code ?limit=} như NestJS: không có → 60; ép vào [1, 200]; không phải số → 60. */
  static int clampLimit(String raw) {
    if (raw == null || raw.isEmpty()) return 60;
    double n;
    try {
      n = Double.parseDouble(raw.trim());
    } catch (NumberFormatException e) {
      return 60;
    }
    if (Double.isNaN(n)) return 60;
    return (int) Math.floor(Math.min(Math.max(n, 1), 200));
  }

  /** {@code content.slice(0, 200)} — cắt theo đơn vị UTF-16 như JavaScript. */
  static String preview(String content) {
    return content.length() <= 200 ? content : content.substring(0, 200);
  }
}
