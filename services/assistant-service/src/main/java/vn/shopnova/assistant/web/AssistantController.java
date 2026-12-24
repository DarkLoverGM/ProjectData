package vn.shopnova.assistant.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.assistant.chat.AssistantService;
import vn.shopnova.assistant.web.AssistantDtos.AssistantChatRequest;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Public;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.web.RateLimit;

@Tag(name = "assistant")
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

  private static final Logger log = LoggerFactory.getLogger(AssistantController.class);

  private final AssistantService assistant;
  private final ObjectMapper mapper;

  public AssistantController(AssistantService assistant, ObjectMapper mapper) {
    this.assistant = assistant;
    this.mapper = mapper;
  }

  /**
   * Chat với trợ lý AI (Gemini), trả về một lần khi xong. Không bắt buộc đăng nhập; nếu có token, trợ
   * lý có thể tra cứu đơn hàng / giỏ hàng của chính người dùng.
   */
  @Operation(summary = "Chat với trợ lý AI (trả về khi xong)")
  @Public
  @PostMapping("/chat")
  @RateLimit(limit = 15, windowMs = 60_000)
  public Map<String, Object> chat(@Valid @RequestBody AssistantChatRequest dto, @CurrentUser AuthUser user) {
    return assistant.chat(dto.toMessages(), user == null ? null : user.id());
  }

  /** Client đã đóng kết nối: dừng sinh câu trả lời. */
  private static final class ClientGone extends RuntimeException {
    ClientGone() {
      super(null, null, false, false);
    }
  }

  /**
   * Bản stream (Server-Sent Events): chữ hiện dần ngay khi model sinh ra. Mỗi sự kiện:
   * {@code data: {"type":"status"|"delta"|"reset"|"done"|"error", ...}}
   */
  @Operation(summary = "Chat với trợ lý AI (Server-Sent Events)")
  @Public
  @PostMapping("/chat/stream")
  @RateLimit(limit = 15, windowMs = 60_000)
  public void chatStream(
      @Valid @RequestBody AssistantChatRequest dto, @CurrentUser AuthUser user, HttpServletResponse res)
      throws IOException {
    res.setStatus(200);
    res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
    res.setHeader("Cache-Control", "no-cache, no-transform");
    res.setHeader("Connection", "keep-alive");
    // Tắt buffer của Nginx để chữ đi thẳng tới trình duyệt
    res.setHeader("X-Accel-Buffering", "no");
    ServletOutputStream out = res.getOutputStream();
    res.flushBuffer();

    boolean[] closed = {false};
    AssistantService.EventSink send =
        ev -> {
          if (closed[0]) throw new ClientGone();
          try {
            out.write(("data: " + mapper.writeValueAsString(ev) + "\n\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
          } catch (IOException e) {
            closed[0] = true;
            throw new ClientGone();
          }
        };

    try {
      assistant.chatStream(dto.toMessages(), user == null ? null : user.id(), send);
    } catch (ClientGone gone) {
      log.debug("Client đóng kết nối stream");
    } catch (RuntimeException err) {
      String message = err instanceof ApiException ? err.getMessage() : "Trợ lý AI gặp lỗi, vui lòng thử lại";
      if (!(err instanceof ApiException)) log.error("Stream lỗi: {}", err.getMessage(), err);
      Map<String, Object> ev = new LinkedHashMap<>();
      ev.put("type", "error");
      ev.put("message", message);
      try {
        send.send(ev);
      } catch (ClientGone ignored) {
        // client đã đi
      }
    }
  }
}
