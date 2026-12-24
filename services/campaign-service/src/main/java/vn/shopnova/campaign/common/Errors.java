package vn.shopnova.campaign.common;

import java.util.List;
import org.springframework.http.HttpStatus;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;

public final class Errors {
  private Errors() {}

  /** 400 với {@code message} là mảng (giống lỗi ValidationPipe của NestJS). */
  public static ApiException validation(String... messages) {
    return ApiException.withBody(
        HttpStatus.BAD_REQUEST,
        String.join("; ", messages),
        ErrorBodies.of(HttpStatus.BAD_REQUEST, List.of(messages)));
  }
}
