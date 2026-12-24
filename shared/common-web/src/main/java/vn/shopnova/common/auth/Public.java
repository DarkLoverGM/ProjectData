package vn.shopnova.common.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Route không bắt buộc đăng nhập. Nếu client vẫn gửi token hợp lệ thì
 * {@link CurrentUser} vẫn được gắn (token sai thì coi như khách).
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Public {}
