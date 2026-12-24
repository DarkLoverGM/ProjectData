package vn.shopnova.coupon.redemption;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Mỗi phút trả lại lượt dùng mã của các redemption {@code reserved} quá {@code shopnova.coupon.reservation-ttl}
 * (mặc định 15 phút, giống job dọn đặt chỗ tồn kho của product-service): order-service chết giữa saga và
 * không bù trừ được. Nếu đơn thật ra đã tạo, order.placed tới sau sẽ ghi nhận lại lượt dùng.
 */
@Component
public class RedemptionCleanupJob {

  private static final Logger log = LoggerFactory.getLogger(RedemptionCleanupJob.class);

  private final CouponRedemptionRepository redemptions;
  private final RedemptionService service;
  private final Duration ttl;

  public RedemptionCleanupJob(CouponRedemptionRepository redemptions, RedemptionService service,
      @Value("${shopnova.coupon.reservation-ttl:15m}") Duration ttl) {
    this.redemptions = redemptions;
    this.service = service;
    this.ttl = ttl;
  }

  @Scheduled(fixedDelay = 60_000, initialDelay = 120_000)
  public void run() {
    try {
      List<UUID> stale = redemptions.findStaleReserved(Instant.now().minus(ttl));
      int n = 0;
      for (UUID reservationId : stale) {
        if (service.expire(reservationId)) n++;
      }
      if (n > 0) log.info("Đã trả lại {} lượt dùng mã giảm giá bị treo quá {}", n, ttl);
    } catch (RuntimeException e) {
      log.error("Lỗi dọn redemption treo: {}", e.getMessage());
    }
  }
}
