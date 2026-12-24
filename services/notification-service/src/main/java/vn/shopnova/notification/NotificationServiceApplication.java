package vn.shopnova.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Socket.IO: đẩy sự kiện realtime từ Redis Pub/Sub tới trình duyệt. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class NotificationServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(NotificationServiceApplication.class, args);
  }
}
