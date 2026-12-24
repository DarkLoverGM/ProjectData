package vn.shopnova.assistant.chat;

import java.util.List;

/** Một tin trong lịch sử hội thoại (role = user | model). */
public record ChatMessage(String role, String text, List<String> productIds) {
  public ChatMessage(String role, String text) {
    this(role, text, null);
  }
}
