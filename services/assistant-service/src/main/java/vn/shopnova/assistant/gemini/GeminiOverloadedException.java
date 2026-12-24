package vn.shopnova.assistant.gemini;

/** Gemini quá tải / lỗi tạm thời (429, 5xx, lỗi giữa stream, stream bị ngắt) → thử lại / đổi model. */
public class GeminiOverloadedException extends RuntimeException {
  public GeminiOverloadedException(String message) {
    super(message);
  }
}
