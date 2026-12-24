package vn.shopnova.media;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Upload ảnh (kiểm tra chữ ký file) và phục vụ /uploads. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MediaServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(MediaServiceApplication.class, args);
  }
}
