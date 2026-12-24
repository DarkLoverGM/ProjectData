package vn.shopnova.assistant.gemini;

/** Quá thời gian chờ (chưa có dữ liệu đầu tiên / quá tổng thời gian) hoặc request bị hủy. */
public class GeminiTimeoutException extends GeminiOverloadedException {
  public GeminiTimeoutException(String message) {
    super(message);
  }
}
