package vn.shopnova.assistant.gemini;

import java.io.IOException;

/** Lớp gửi HTTP tới Gemini (tách riêng để test giả lập được như stub fetch bên NestJS). */
public interface GeminiTransport {

  /**
   * POST JSON tới {@code url}, chờ tới khi có status + header rồi trả về; body đọc dần qua
   * {@link Response#lines()}. {@code cancel} hủy được cả lúc đang chờ header lẫn lúc đọc body.
   */
  Response post(String url, String apiKey, byte[] body, Cancellation cancel) throws IOException;

  record Response(int status, LineSource lines) {}
}
