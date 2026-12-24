package vn.shopnova.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Tài khoản, đăng nhập JWT + refresh token, phân quyền. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AuthServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(AuthServiceApplication.class, args);
  }
}
