package vn.shopnova.assistant.chat;

import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Các "công cụ" trợ lý được gọi (function calling) + tra cứu sẵn. Chỉ đọc dữ liệu. */
public interface AssistantToolExecutor {

  /** Chạy công cụ {@code name}; kết quả là JSON đưa lại cho model. */
  Object execute(String name, ObjectNode args, ToolContext ctx);

  /**
   * Tra cứu sẵn theo câu hỏi hiện tại (null = không có gì để tra). {@code history} = các tin trước
   * tin hiện tại.
   */
  JsonNode prefetch(String question, ToolContext ctx, List<ChatMessage> history);
}
