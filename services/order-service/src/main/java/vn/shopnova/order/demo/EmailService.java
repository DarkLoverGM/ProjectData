package vn.shopnova.order.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/** Lab 04 phần A: mô phỏng gửi Email xác nhận (5 giây), không gửi Email thật. */
@Service
public class EmailService {

  private static final Logger log = LoggerFactory.getLogger(EmailService.class);
  static final long EMAIL_MILLIS = 5000;

  /** Đồng bộ: chạy trên luồng của người gọi (Request Thread hoặc luồng Consumer Redis Stream). */
  public void sendEmail(String content) throws InterruptedException {
    log.info("Bắt đầu gửi Email: {}", content);
    log.info("Email Thread: {}", Thread.currentThread().getName());
    Thread.sleep(EMAIL_MILLIS);
    log.info("Gửi Email thành công");
  }

  /**
   * Bất đồng bộ (@Async, cần @EnableAsync ở OrderServiceApplication): gọi qua Spring proxy nên chạy
   * trên luồng của TaskExecutor, Request Thread trả Response ngay.
   */
  @Async
  public void sendEmailAsync(String content) throws InterruptedException {
    sendEmail(content);
  }
}
