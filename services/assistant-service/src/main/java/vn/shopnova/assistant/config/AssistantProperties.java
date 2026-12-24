package vn.shopnova.assistant.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình trợ lý (application.yml → biến môi trường GEMINI_API_KEY, GEMINI_MODEL,
 * GEMINI_FALLBACK_MODELS, ASSISTANT_MAX_CONCURRENT).
 */
@ConfigurationProperties("assistant")
public record AssistantProperties(
    String geminiApiKey,
    String geminiModel,
    String geminiFallbackModels,
    String maxConcurrent,
    String geminiBaseUrl) {

  public static final int DEFAULT_MAX_CONCURRENT = 8;

  public String apiKey() {
    return geminiApiKey == null || geminiApiKey.isBlank() ? null : geminiApiKey.trim();
  }

  /** Model chính + các model dự phòng (bỏ trùng, giữ thứ tự). */
  public List<String> models() {
    List<String> out = new ArrayList<>();
    String main = geminiModel == null || geminiModel.isBlank() ? "gemini-flash-lite-latest" : geminiModel.trim();
    out.add(main);
    String fallback = geminiFallbackModels == null ? "gemini-3.1-flash-lite" : geminiFallbackModels;
    for (String m : fallback.split(",")) {
      String t = m.trim();
      if (!t.isEmpty() && !out.contains(t)) out.add(t);
    }
    return out;
  }

  /** Số cuộc chat xử lý cùng lúc trên 1 instance (số nguyên dương, sai thì 8). */
  public int maxConcurrentOrDefault() {
    try {
      int n = Integer.parseInt(maxConcurrent == null ? "" : maxConcurrent.trim());
      return n > 0 ? n : DEFAULT_MAX_CONCURRENT;
    } catch (NumberFormatException e) {
      return DEFAULT_MAX_CONCURRENT;
    }
  }

  public String baseUrl() {
    return geminiBaseUrl == null || geminiBaseUrl.isBlank()
        ? "https://generativelanguage.googleapis.com/v1beta"
        : geminiBaseUrl.trim();
  }
}
