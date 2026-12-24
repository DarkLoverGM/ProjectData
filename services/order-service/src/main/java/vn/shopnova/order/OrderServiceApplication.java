package vn.shopnova.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Đặt hàng (PoW, hàng đợi FIFO, saga), thanh toán, giao hàng. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@EnableAsync // Lab 04: kích hoạt @Async (EmailService demo, OrderEventProducer)
public class OrderServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(OrderServiceApplication.class, args);
  }
}
