package vn.shopnova.product.ref;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.internal.InternalClient;

class RefDataClientTest {

  private static CategorySummary category(UUID id, Instant deletedAt) {
    return new CategorySummary(
        id, Instant.now(), Instant.now(), deletedAt, "Điện thoại", "dien-thoai", null, null, null, true, 0,
        new ArrayList<>(List.of(new SpecField("ram", "RAM", "number", "GB", null, true, false))));
  }

  @Test
  @SuppressWarnings({"unchecked", "rawtypes"})
  void fetchesOnlyMissingIdsInOneBatchAndCachesEach() {
    InternalClient internal = mock(InternalClient.class);
    InternalClient.Target target = mock(InternalClient.Target.class);
    when(internal.service("category-service")).thenReturn(target);
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    UUID missing = UUID.randomUUID();
    when(target.post(eq("/internal/categories/batch"), any(), any(ParameterizedTypeReference.class)))
        .thenReturn(List.of(category(a, null), category(b, Instant.now())));

    RefDataClient refs = new RefDataClient(internal, new ConcurrentMapCacheManager());
    Map<UUID, CategorySummary> first = refs.categories(List.of(a, b, missing));
    assertEquals(2, first.size());
    assertTrue(first.get(b).deleted());
    assertNull(first.get(missing));

    // Lần 2: a, b nằm trong cache → chỉ hỏi lại id chưa có
    when(target.post(eq("/internal/categories/batch"), any(), any(ParameterizedTypeReference.class)))
        .thenReturn(List.of());
    Map<UUID, CategorySummary> second = refs.categories(List.of(a, b, missing));
    assertEquals(first.keySet(), second.keySet());
    ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
    verify(target, times(2)).post(eq("/internal/categories/batch"), body.capture(), any(ParameterizedTypeReference.class));
    assertEquals(Map.of("ids", List.of(missing)), body.getAllValues().get(1));

    // category.changed → xóa cache → lần sau hỏi lại
    refs.evictCategory(a);
    refs.categories(List.of(a));
    verify(target, times(3)).post(eq("/internal/categories/batch"), any(), any(ParameterizedTypeReference.class));
  }

  @Test
  @SuppressWarnings({"unchecked", "rawtypes"})
  void orEmptySwallowsUnavailableService() {
    InternalClient internal = mock(InternalClient.class);
    InternalClient.Target target = mock(InternalClient.Target.class);
    when(internal.service("brand-service")).thenReturn(target);
    when(target.post(any(), any(), any(ParameterizedTypeReference.class)))
        .thenThrow(ApiException.serviceUnavailable("down"));
    RefDataClient refs = new RefDataClient(internal, new ConcurrentMapCacheManager());
    assertTrue(refs.orEmpty("brand", () -> refs.brands(List.of(UUID.randomUUID()))).isEmpty());
  }

  /** Giá trị cache phải đọc lại được bằng đúng serializer của CacheAutoConfiguration (common-messaging). */
  @Test
  void summariesRoundTripThroughRedisSerializer() {
    var serializer = GenericJacksonJsonRedisSerializer.builder().enableUnsafeDefaultTyping().build();
    Object[] values = {
      category(UUID.randomUUID(), null),
      new CategorySummary(UUID.randomUUID(), Instant.now(), Instant.now(), null, "x", "x", null, null, null, true, 0, List.of()),
      new BrandSummary(UUID.randomUUID(), Instant.now(), Instant.now(), null, "Apple", "apple", null, null, null, true),
      new ShopSummary(UUID.randomUUID(), Instant.now(), Instant.now(), UUID.randomUUID(), "Shop", "shop", null, null, null,
          "approved", 0, new BigDecimal("0.00"), new BigDecimal("1234.50"), 4.5)
    };
    for (Object v : values) assertEquals(v, serializer.deserialize(serializer.serialize(v)));
  }
}
