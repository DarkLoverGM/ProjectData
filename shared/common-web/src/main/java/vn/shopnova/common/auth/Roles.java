package vn.shopnova.common.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Giới hạn route cho các vai trò (giống decorator {@code @Roles(...)} bên NestJS).
 * Đặt trên method hoặc class controller.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Roles {
  String ADMIN = "admin";
  String STAFF = "staff";
  String SELLER = "seller";
  String SHIPPER = "shipper";
  String CUSTOMER = "customer";

  String[] value();
}
