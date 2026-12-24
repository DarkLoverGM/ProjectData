package vn.shopnova.chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;
import vn.shopnova.common.messaging.RealtimePublisher;
import vn.shopnova.chat.ChatDtos.SendMessageRequest;
import vn.shopnova.chat.ChatDtos.StartConversationRequest;
import vn.shopnova.chat.ChatViews.ConversationView;
import vn.shopnova.chat.ChatViews.MessageView;
import vn.shopnova.chat.client.Lookups;
import vn.shopnova.chat.client.ProductClient;
import vn.shopnova.chat.client.ShopClient;
import vn.shopnova.chat.client.AuthClient;

@Service
public class ChatService {

  private static final Logger log = LoggerFactory.getLogger(ChatService.class);

  private final ConversationRepository conversations;
  private final ChatMessageRepository messages;
  private final AuthClient auth;
  private final ProductClient products;
  private final ShopClient shops;
  private final RealtimePublisher realtime;
  private final TransactionTemplate tx;

  public ChatService(
      ConversationRepository conversations,
      ChatMessageRepository messages,
      AuthClient auth,
      ProductClient products,
      ShopClient shops,
      RealtimePublisher realtime,
      PlatformTransactionManager txm) {
    this.conversations = conversations;
    this.messages = messages;
    this.auth = auth;
    this.products = products;
    this.shops = shops;
    this.realtime = realtime;
    this.tx = new TransactionTemplate(txm);
  }

  public ConversationView startOrGetConversation(UUID currentUserId, StartConversationRequest dto) {
    UUID sellerId = dto.sellerId();
    UUID shopId = dto.shopId();
    UUID productId = dto.productId();
    JsonNode knownProduct = null;
    JsonNode knownShop = null;

    if (productId != null && (sellerId == null || shopId == null)) {
      knownProduct = products.productsByIds(List.of(productId)).get(productId);
      if (knownProduct == null) throw ApiException.notFound("Không tìm thấy sản phẩm");
      UUID productShopId = uuid(knownProduct.get("shopId"));
      if (productShopId != null) {
        shopId = productShopId;
        sellerId = uuid(knownProduct.get("shopOwnerId"));
      }
    }

    if (shopId != null && sellerId == null) {
      knownShop = shops.shop(shopId).orElseThrow(() -> ApiException.notFound("Không tìm thấy gian hàng"));
      sellerId = uuid(knownShop.get("ownerId"));
    }

    // Fallback: sản phẩm của Sàn (chưa gắn shop riêng) -> chat với Admin/CSKH đầu tiên
    if (sellerId == null) {
      JsonNode admin =
          auth
              .firstAdmin()
              .orElseThrow(() -> ApiException.badRequest("Không xác định được người bán để nhắn tin"));
      sellerId = uuid(admin.get("id"));
      if (sellerId == null) throw ApiException.badRequest("Không xác định được người bán để nhắn tin");
    }

    if (sellerId.equals(currentUserId)) {
      throw ApiException.badRequest(
          "Bạn là chủ gian hàng của sản phẩm này, không thể tự nhắn tin cho chính mình");
    }

    Optional<Conversation> found = conversations.findOneBetween(currentUserId, sellerId);
    Conversation conversation;
    if (found.isEmpty()) {
      // Không còn khóa ngoại tới bảng users: kiểm tra người bán tồn tại trước khi tạo hội thoại
      Map<UUID, JsonNode> users = auth.usersByIds(List.of(currentUserId, sellerId));
      if (!users.containsKey(sellerId)) throw ApiException.notFound("Không tìm thấy người bán");
      conversation = createOrGetExisting(currentUserId, sellerId, shopId, productId);
      return format(List.of(conversation), Map.of(), users, knownShop, knownProduct).getFirst();
    }

    conversation = found.get();
    boolean productChanged = productId != null && !productId.equals(conversation.getProductId());
    boolean shopChanged = shopId != null && !shopId.equals(conversation.getShopId());
    if (productChanged || shopChanged) {
      if (productId != null) conversation.setProductId(productId);
      if (shopId != null) conversation.setShopId(shopId);
      conversation = conversations.saveAndFlush(conversation);
    }
    return format(List.of(conversation), Map.of(), null, knownShop, knownProduct).getFirst();
  }

  /** Hai người bấm "Chat" cùng lúc: ràng buộc unique (buyerId, sellerId) chặn bản trùng → lấy lại. */
  private Conversation createOrGetExisting(UUID buyerId, UUID sellerId, UUID shopId, UUID productId) {
    Conversation c = new Conversation();
    c.setBuyerId(buyerId);
    c.setSellerId(sellerId);
    c.setShopId(shopId);
    c.setProductId(productId);
    try {
      return conversations.saveAndFlush(c);
    } catch (DataIntegrityViolationException e) {
      return conversations
          .findOneBetween(buyerId, sellerId)
          .orElseThrow(() -> ApiException.notFound("Không thể khởi tạo cuộc trò chuyện"));
    }
  }

  public List<ConversationView> listMyConversations(UUID userId) {
    List<Conversation> list = conversations.findMine(userId);
    if (list.isEmpty()) return List.of();
    Map<UUID, Long> unread = new HashMap<>();
    for (Object[] row : messages.countUnreadByConversation(list.stream().map(Conversation::getId).toList(), userId)) {
      unread.put((UUID) row[0], ((Number) row[1]).longValue());
    }
    return format(list, unread, null, null, null);
  }

  public Map<String, Long> getUnreadCount(UUID userId) {
    return Map.of("unreadCount", messages.countUnreadForUser(userId));
  }

  public List<MessageView> getMessages(UUID conversationId, UUID userId, int limit) {
    Conversation conv =
        conversations
            .findById(conversationId)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy cuộc trò chuyện"));
    if (!conv.isParticipant(userId)) {
      throw ApiException.forbidden("Bạn không có quyền xem cuộc trò chuyện này");
    }

    // Đánh dấu đã đọc các tin nhắn từ đối phương
    messages.markRead(conversationId, userId);

    List<ChatMessage> rows =
        messages.findByConversationId(
            conversationId,
            PageRequest.of(0, Math.min(Math.max(limit, 1), 200), Sort.by(Sort.Direction.ASC, "createdAt")));
    Map<UUID, JsonNode> senders =
        Lookups.soft("người gửi tin nhắn", () -> auth.usersByIds(rows.stream().map(ChatMessage::getSenderId).toList()));
    return rows.stream().map(m -> ChatViews.message(m, senders.get(m.getSenderId()))).toList();
  }

  public MessageView sendMessage(UUID conversationId, UUID senderId, SendMessageRequest dto) {
    validateContent(dto);
    Conversation conv =
        conversations
            .findById(conversationId)
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy cuộc trò chuyện"));
    if (!conv.isParticipant(senderId)) {
      throw ApiException.forbidden("Bạn không có quyền gửi tin nhắn vào đây");
    }

    String content = dto.content().trim();
    if (content.isEmpty()) {
      throw ApiException.badRequest("Nội dung tin nhắn không được để trống");
    }

    ChatMessage saved =
        tx.execute(
            status -> {
              ChatMessage msg = new ChatMessage();
              msg.setConversationId(conversationId);
              msg.setSenderId(senderId);
              msg.setContent(content);
              msg.setProductId(dto.productId());
              msg.setRead(false);
              ChatMessage m = messages.saveAndFlush(msg);

              Conversation c = conversations.findById(conversationId).orElseThrow();
              c.setLastMessageText(ChatViews.preview(content));
              c.setLastMessageAt(m.getCreatedAt());
              if (dto.productId() != null) c.setProductId(dto.productId());
              conversations.save(c);
              return m;
            });

    JsonNode sender = null;
    try {
      sender = auth.usersByIds(List.of(senderId)).get(senderId);
    } catch (ApiException e) {
      // Tin nhắn đã lưu: không làm hỏng thao tác chỉ vì thiếu thông tin hiển thị người gửi
      log.warn("Không lấy được thông tin người gửi {}: {}", senderId, e.getMessage());
    }
    MessageView payload = ChatViews.message(Objects.requireNonNull(saved), sender);

    // Push realtime tới cả người mua và người bán qua WebSocket
    realtime.toUser(conv.getBuyerId().toString(), "chat:message", payload);
    realtime.toUser(conv.getSellerId().toString(), "chat:message", payload);
    return payload;
  }

  /** IsString + IsNotEmpty(message) + MaxLength(2000), trả mảng thông báo như ValidationPipe. */
  static void validateContent(SendMessageRequest dto) {
    List<String> errors = new ArrayList<>();
    String content = dto == null ? null : dto.content();
    if (content == null) {
      errors.add("content must be a string");
      errors.add("Nội dung tin nhắn không được để trống");
    } else {
      if (content.isEmpty()) errors.add("Nội dung tin nhắn không được để trống");
      if (content.length() > 2000) errors.add("content must be shorter than or equal to 2000 characters");
    }
    if (!errors.isEmpty()) {
      throw ApiException.withBody(
          HttpStatus.BAD_REQUEST, errors.getFirst(), ErrorBodies.of(HttpStatus.BAD_REQUEST, errors));
    }
  }

  /**
   * Gắn buyer/seller (1 lần gọi lô auth), product (1 lần gọi lô product) và shop (1 lần gọi lô shop)
   * cho danh sách hội thoại. Service nào lỗi thì field lồng tương ứng để null.
   */
  private List<ConversationView> format(
      List<Conversation> list,
      Map<UUID, Long> unread,
      Map<UUID, JsonNode> knownUsers,
      JsonNode knownShop,
      JsonNode knownProduct) {
    List<UUID> userIds = new ArrayList<>();
    List<UUID> shopIds = new ArrayList<>();
    List<UUID> productIds = new ArrayList<>();
    UUID knownShopId = knownShop == null ? null : uuid(knownShop.get("id"));
    UUID knownProductId = knownProduct == null ? null : uuid(knownProduct.get("id"));
    for (Conversation c : list) {
      userIds.add(c.getBuyerId());
      userIds.add(c.getSellerId());
      if (c.getShopId() != null && !c.getShopId().equals(knownShopId)) shopIds.add(c.getShopId());
      if (c.getProductId() != null && !c.getProductId().equals(knownProductId)) productIds.add(c.getProductId());
    }
    Map<UUID, JsonNode> users =
        knownUsers != null ? knownUsers : Lookups.soft("user của hội thoại", () -> auth.usersByIds(userIds));
    Map<UUID, JsonNode> productMap =
        new HashMap<>(Lookups.soft("sản phẩm của hội thoại", () -> products.productsByIds(productIds)));
    if (knownProductId != null) productMap.put(knownProductId, knownProduct);
    Map<UUID, JsonNode> shopMap = new HashMap<>(Lookups.soft("shop của hội thoại", () -> shops.shopsByIds(shopIds)));
    if (knownShopId != null) shopMap.put(knownShopId, knownShop);

    return list.stream()
        .map(
            c ->
                ChatViews.conversation(
                    c,
                    unread.getOrDefault(c.getId(), 0L),
                    users.get(c.getBuyerId()),
                    users.get(c.getSellerId()),
                    c.getShopId() == null ? null : shopMap.get(c.getShopId()),
                    c.getProductId() == null ? null : productMap.get(c.getProductId())))
        .toList();
  }

  private static UUID uuid(JsonNode n) {
    if (n == null || n.isNull()) return null;
    String s = n.asString("");
    if (s.isEmpty()) return null;
    try {
      return UUID.fromString(s);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
