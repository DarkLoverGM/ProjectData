package vn.shopnova.coupon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Mã giảm giá, kho voucher, lượt dùng mã. */
@SpringBootApplication
@EnableScheduling
public class CouponServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(CouponServiceApplication.class, args);
  }
}
