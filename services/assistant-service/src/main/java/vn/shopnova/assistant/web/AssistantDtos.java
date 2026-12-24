package vn.shopnova.assistant.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import vn.shopnova.assistant.chat.ChatMessage;

/** DTO của /api/assistant (thông báo lỗi giống class-validator bên NestJS). */
public final class AssistantDtos {

  private AssistantDtos() {}

  public record AssistantMessage(
      @NotNull(message = "role must be one of the following values: user, model")
          @Pattern(regexp = "user|model", message = "role must be one of the following values: user, model")
          String role,
      @NotNull(message = "text must be a string")
          @Size(min = 1, message = "text must be longer than or equal to 1 characters")
          @Size(max = 2000, message = "text must be shorter than or equal to 2000 characters")
          String text,
      @Size(max = 10, message = "productIds must contain no more than 10 elements")
          List<
                  @NotNull(message = "each value in productIds must be a UUID")
                  @Pattern(
                      regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                      message = "each value in productIds must be a UUID")
                  String>
              productIds) {

    ChatMessage toMessage() {
      return new ChatMessage(role, text, productIds);
    }
  }

  public record AssistantChatRequest(
      @NotNull(message = "messages must be an array")
          @Size(min = 1, message = "messages must contain at least 1 elements")
          @Size(max = 20, message = "messages must contain no more than 20 elements")
          List<@NotNull(message = "nested property messages must be either object or array") @Valid AssistantMessage>
              messages) {

    public List<ChatMessage> toMessages() {
      return messages.stream().map(AssistantMessage::toMessage).toList();
    }
  }
}
