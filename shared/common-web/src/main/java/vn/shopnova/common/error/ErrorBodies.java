package vn.shopnova.common.error;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

public final class ErrorBodies {
  private ErrorBodies() {}

  /** Body lỗi chuẩn NestJS. {@code message} có thể là String hoặc List<String>. */
  public static Map<String, Object> of(HttpStatus status, Object message) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("message", message);
    body.put("error", status.getReasonPhrase());
    body.put("statusCode", status.value());
    return body;
  }
}
