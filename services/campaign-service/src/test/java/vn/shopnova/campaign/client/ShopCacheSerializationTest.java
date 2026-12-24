package vn.shopnova.campaign.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;

/** ShopDto phải đọc lại được bằng đúng serializer cache của common-messaging (cache shopSummary). */
class ShopCacheSerializationTest {

  @Test
  void shopDtoRoundTrips() {
    GenericJacksonJsonRedisSerializer serializer =
        GenericJacksonJsonRedisSerializer.builder().enableUnsafeDefaultTyping().build();
    ShopDto s = new ShopDto(
        UUID.randomUUID(), Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"),
        UUID.randomUUID(), "Shop A", "shop-a", null, "mô tả", null, "approved", 2,
        new BigDecimal("0.00"), new BigDecimal("125000.50"), 4.5);
    Object back = serializer.deserialize(serializer.serialize(s));
    assertThat(back).isEqualTo(s);
  }
}
