package vn.shopnova.common.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Giới hạn tần suất sliding-window theo userId (hoặc IP) + route, trả 429 + Retry-After. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
  int limit();

  long windowMs();
}
