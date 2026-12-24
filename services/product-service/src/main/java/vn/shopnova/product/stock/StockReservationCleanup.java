package vn.shopnova.product.stock;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Mỗi phút: tự release các reservation còn "reserved" quá 15 phút. */
@Component
public class StockReservationCleanup {

  private static final Logger log = LoggerFactory.getLogger(StockReservationCleanup.class);

  private final StockService stock;

  public StockReservationCleanup(StockService stock) {
    this.stock = stock;
  }

  @Scheduled(fixedDelayString = "${product.stock.cleanup-interval-ms:60000}", initialDelay = 30_000)
  public void releaseExpired() {
    try {
      for (UUID id : stock.findExpired(200)) {
        try {
          stock.release(id);
          log.warn("Đã tự giải phóng reservation quá hạn {}", id);
        } catch (RuntimeException e) {
          log.warn("Không giải phóng được reservation {}: {}", id, e.getMessage());
        }
      }
    } catch (RuntimeException e) {
      log.warn("Lỗi dọn reservation quá hạn: {}", e.getMessage());
    }
  }
}
