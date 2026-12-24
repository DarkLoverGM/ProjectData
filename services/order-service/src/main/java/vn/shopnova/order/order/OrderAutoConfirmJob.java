package vn.shopnova.order.order;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.shopnova.order.config.OrderProperties;

/**
 * Mỗi phút chuyển các đơn 'pending' không có hoạt động quá AUTO_CONFIRM_IDLE_MINUTES (mặc định 120)
 * sang 'confirmed'. Cập nhật có điều kiện nên chạy nhiều instance cùng lúc vẫn an toàn.
 */
@Component
public class OrderAutoConfirmJob {

  private static final Logger log = LoggerFactory.getLogger(OrderAutoConfirmJob.class);

  private final OrderService orders;
  private final OrderProperties props;

  public OrderAutoConfirmJob(OrderService orders, OrderProperties props) {
    this.orders = orders;
    this.props = props;
    log.info("Đã bật tự động xác nhận đơn hàng sau {} phút không có hoạt động", props.autoConfirmIdleMinutes());
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
  public void run() {
    try {
      int count = orders.autoConfirmIdleOrders(Duration.ofMinutes(props.autoConfirmIdleMinutes()));
      if (count > 0) {
        log.info("Đã tự động xác nhận {} đơn hàng sau {} phút không có hoạt động.", count,
            props.autoConfirmIdleMinutes());
      }
    } catch (RuntimeException e) {
      log.error("Lỗi auto-confirm đơn hàng: {}", e.getMessage());
    }
  }
}
