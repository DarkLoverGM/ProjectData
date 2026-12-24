package vn.shopnova.brand;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;

/** Giá trị cache danh sách thương hiệu đọc lại được bằng serializer của CacheAutoConfiguration. */
class CacheSerializationTest {

  @Test
  void brandListRoundTrips() {
    var serializer = GenericJacksonJsonRedisSerializer.builder().enableUnsafeDefaultTyping().build();
    List<BrandDto> value = new ArrayList<>();
    value.add(new BrandDto(UUID.randomUUID(), Instant.now(), Instant.now(), null, "Apple", "apple", null, "d", "https://apple.com", true));
    value.add(new BrandDto(UUID.randomUUID(), Instant.now(), Instant.now(), Instant.now(), "Sony", "sony", "http://x/y.png", null, null, false));
    assertEquals(value, serializer.deserialize(serializer.serialize(value)));
    List<BrandDto> empty = new ArrayList<>();
    assertEquals(empty, serializer.deserialize(serializer.serialize(empty)));
  }
}
