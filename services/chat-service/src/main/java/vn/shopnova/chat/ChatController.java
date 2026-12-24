package vn.shopnova.chat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.chat.ChatDtos.SendMessageRequest;
import vn.shopnova.chat.ChatDtos.StartConversationRequest;
import vn.shopnova.chat.ChatViews.ConversationView;
import vn.shopnova.chat.ChatViews.MessageView;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

  private final ChatService service;

  public ChatController(ChatService service) {
    this.service = service;
  }

  @PostMapping("/conversations")
  @ResponseStatus(HttpStatus.CREATED)
  public ConversationView startOrGet(
      @CurrentUser AuthUser user, @RequestBody(required = false) StartConversationRequest dto) {
    StartConversationRequest body = dto == null ? new StartConversationRequest(null, null, null) : dto;
    return service.startOrGetConversation(UUID.fromString(user.id()), body);
  }

  @GetMapping("/conversations")
  public List<ConversationView> listMine(@CurrentUser AuthUser user) {
    return service.listMyConversations(UUID.fromString(user.id()));
  }

  @GetMapping("/unread-count")
  public Map<String, Long> unreadCount(@CurrentUser AuthUser user) {
    return service.getUnreadCount(UUID.fromString(user.id()));
  }

  @GetMapping("/conversations/{id}/messages")
  public List<MessageView> getMessages(
      @CurrentUser AuthUser user,
      @PathVariable UUID id,
      @RequestParam(required = false) String limit) {
    return service.getMessages(id, UUID.fromString(user.id()), ChatViews.clampLimit(limit));
  }

  @PostMapping("/conversations/{id}/messages")
  @ResponseStatus(HttpStatus.CREATED)
  public MessageView sendMessage(
      @CurrentUser AuthUser user,
      @PathVariable UUID id,
      @RequestBody(required = false) SendMessageRequest dto) {
    return service.sendMessage(id, UUID.fromString(user.id()), dto == null ? new SendMessageRequest(null, null) : dto);
  }
}
