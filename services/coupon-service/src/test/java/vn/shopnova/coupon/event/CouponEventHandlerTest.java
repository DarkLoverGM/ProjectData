package vn.shopnova.coupon.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.coupon.redemption.RedemptionService.OrderRef;

class CouponEventHandlerTest {

  final ObjectMapper mapper = JsonMapper.builder().build();

  @Test
  void picksSplitOrderCarryingCoupon() {
    UUID first = UUID.randomUUID();
    UUID holder = UUID.randomUUID();
    UUID coupon = UUID.randomUUID();
    JsonNode p = mapper.readTree("""
        {"couponId":"%s","orders":[
          {"id":"%s","orderCode":"ORD-1","createdAt":"2026-12-01T10:00:00Z","couponId":null},
          {"id":"%s","orderCode":"ORD-2","createdAt":"2026-12-01T10:00:01.123Z","couponId":"%s"}]}
        """.formatted(coupon, first, holder, coupon));
    OrderRef ref = CouponEventHandler.couponOrder(p);
    assertThat(ref.id()).isEqualTo(holder);
    assertThat(ref.orderCode()).isEqualTo("ORD-2");
    assertThat(ref.createdAt()).isEqualTo(Instant.parse("2026-12-01T10:00:01.123Z"));
  }

  @Test
  void missingOrdersGivesNull() {
    assertThat(CouponEventHandler.couponOrder(mapper.readTree("{\"orderIds\":[]}"))).isNull();
  }

  @Test
  void parsesNumericInstants() {
    assertThat(CouponEventHandler.instant(mapper.readTree("1764583200.5")))
        .isEqualTo(Instant.ofEpochSecond(1764583200L, 500_000_000L));
    assertThat(CouponEventHandler.instant(mapper.readTree("1764583200123")))
        .isEqualTo(Instant.ofEpochMilli(1764583200123L));
  }
}
