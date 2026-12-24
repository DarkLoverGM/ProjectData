package vn.shopnova.common.error;

import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Lỗi nghiệp vụ trả về client theo đúng định dạng NestJS:
 * {@code { "statusCode": 400, "message": "...", "error": "Bad Request" }}.
 * Dùng {@link #withBody} khi cần trả nguyên một object (vd. lỗi lan truyền từ service khác).
 */
public class ApiException extends RuntimeException {

  private final HttpStatus status;
  private final transient Map<String, Object> body;
  private final transient Map<String, String> headers;

  public ApiException(HttpStatus status, String message) {
    this(status, message, null, Map.of());
  }

  private ApiException(
      HttpStatus status, String message, Map<String, Object> body, Map<String, String> headers) {
    super(message);
    this.status = status;
    this.body = body;
    this.headers = headers;
  }

  public static ApiException withBody(HttpStatus status, String message, Map<String, Object> body) {
    return new ApiException(status, message, body, Map.of());
  }

  public ApiException withHeader(String name, String value) {
    Map<String, String> h = new java.util.LinkedHashMap<>(headers);
    h.put(name, value);
    return new ApiException(status, getMessage(), body, h);
  }

  public HttpStatus status() {
    return status;
  }

  /** Body tùy biến (null = dùng định dạng chuẩn). */
  public Map<String, Object> body() {
    return body;
  }

  public Map<String, String> headers() {
    return headers;
  }

  public static ApiException badRequest(String message) {
    return new ApiException(HttpStatus.BAD_REQUEST, message);
  }

  public static ApiException unauthorized(String message) {
    return new ApiException(HttpStatus.UNAUTHORIZED, message);
  }

  public static ApiException forbidden(String message) {
    return new ApiException(HttpStatus.FORBIDDEN, message);
  }

  public static ApiException notFound(String message) {
    return new ApiException(HttpStatus.NOT_FOUND, message);
  }

  public static ApiException conflict(String message) {
    return new ApiException(HttpStatus.CONFLICT, message);
  }

  public static ApiException tooManyRequests(String message) {
    return new ApiException(HttpStatus.TOO_MANY_REQUESTS, message);
  }

  public static ApiException serviceUnavailable(String message) {
    return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, message);
  }

  public static ApiException internal(String message) {
    return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, message);
  }
}
