package vn.shopnova.common.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Chuyển mọi lỗi về định dạng JSON giống NestJS để frontend không phải sửa. */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<Map<String, Object>> handleApi(ApiException ex) {
    HttpHeaders headers = new HttpHeaders();
    ex.headers().forEach(headers::add);
    Map<String, Object> body =
        ex.body() != null ? ex.body() : ErrorBodies.of(ex.status(), ex.getMessage());
    return ResponseEntity.status(ex.status()).headers(headers).body(body);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
    List<String> messages = new ArrayList<>();
    ex.getBindingResult().getFieldErrors().forEach(e -> messages.add(fieldMessage(e)));
    ex.getBindingResult().getGlobalErrors().forEach(e -> messages.add(e.getDefaultMessage()));
    return bad(messages);
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  public ResponseEntity<Map<String, Object>> handleMethodValidation(
      HandlerMethodValidationException ex) {
    List<String> messages = new ArrayList<>();
    ex.getAllErrors().forEach(e -> messages.add(e.getDefaultMessage()));
    return bad(messages);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<Map<String, Object>> handleConstraint(ConstraintViolationException ex) {
    List<String> messages = new ArrayList<>();
    ex.getConstraintViolations()
        .forEach(v -> messages.add(v.getPropertyPath() + " " + v.getMessage()));
    return bad(messages);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<Map<String, Object>> handleTypeMismatch(
      MethodArgumentTypeMismatchException ex) {
    String expected =
        ex.getRequiredType() != null && ex.getRequiredType().getSimpleName().equals("UUID")
            ? "uuid"
            : ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "value";
    return ResponseEntity.badRequest()
        .body(
            ErrorBodies.of(
                HttpStatus.BAD_REQUEST, "Validation failed (" + expected + " is expected)"));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MissingServletRequestParameterException.class,
    MissingRequestHeaderException.class,
    MissingServletRequestPartException.class,
    HttpMediaTypeNotSupportedException.class
  })
  public ResponseEntity<Map<String, Object>> handleBadInput(Exception ex) {
    String msg =
        ex instanceof HttpMessageNotReadableException
            ? "Dữ liệu gửi lên không hợp lệ (JSON sai định dạng hoặc sai kiểu)"
            : ex.getMessage();
    return ResponseEntity.badRequest().body(ErrorBodies.of(HttpStatus.BAD_REQUEST, msg));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Map<String, Object>> handleTooLarge(MaxUploadSizeExceededException ex) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(ErrorBodies.of(HttpStatus.PAYLOAD_TOO_LARGE, "File too large"));
  }

  @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class})
  public ResponseEntity<Map<String, Object>> handleNotFound(
      Exception ex, HttpServletRequest req) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ErrorBodies.of(
                HttpStatus.NOT_FOUND, "Cannot " + req.getMethod() + " " + req.getRequestURI()));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<Map<String, Object>> handleIntegrity(DataIntegrityViolationException ex) {
    log.warn("Vi phạm ràng buộc dữ liệu: {}", ex.getMostSpecificCause().getMessage());
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ErrorBodies.of(HttpStatus.CONFLICT, "Dữ liệu bị trùng hoặc vi phạm ràng buộc"));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> handleOther(Exception ex) {
    log.error("Lỗi không mong đợi", ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ErrorBodies.of(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error"));
  }

  /**
   * Thông báo mặc định của Jakarta ("must not be blank") được ghép tên field phía trước như
   * class-validator; thông báo tự viết ({@code message = "..."}) được giữ nguyên.
   */
  private static String fieldMessage(org.springframework.validation.FieldError e) {
    String msg = e.getDefaultMessage();
    try {
      jakarta.validation.ConstraintViolation<?> v = e.unwrap(jakarta.validation.ConstraintViolation.class);
      String template = v.getMessageTemplate();
      if (template != null && !template.startsWith("{")) return msg;
    } catch (RuntimeException ignored) {
      // không phải lỗi từ Bean Validation (vd. lỗi binding kiểu dữ liệu)
    }
    return e.getField() + " " + msg;
  }

  private ResponseEntity<Map<String, Object>> bad(List<String> messages) {
    return ResponseEntity.badRequest().body(ErrorBodies.of(HttpStatus.BAD_REQUEST, messages));
  }
}
