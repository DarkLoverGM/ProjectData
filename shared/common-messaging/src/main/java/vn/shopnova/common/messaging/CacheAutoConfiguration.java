package vn.shopnova.common.messaging;

import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Cache dùng Redis cho mọi service: {@code @Cacheable("categories")}, {@code @CacheEvict(...)}.
 * Key có tiền tố {@code shopnova:cache:<tên-service>:<cacheName>::} (mỗi service một vùng riêng), giá trị lưu JSON (kèm kiểu để đọc lại đúng class),
 * Lưu ý: giá trị trả về nên là record/DTO hoặc {@code ArrayList} — list bất biến ở cấp ngoài cùng
 * ({@code List.of}, {@code stream().toList()}) không mang thông tin kiểu nên không đọc lại được.
 * TTL mặc định {@code shopnova.cache.ttl} (10 phút). Tắt bằng {@code shopnova.cache.enabled=false}.
 */
@AutoConfiguration
@EnableCaching
@ConditionalOnProperty(prefix = "shopnova.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CacheAutoConfiguration implements org.springframework.cache.annotation.CachingConfigurer {

  private static final org.slf4j.Logger log =
      org.slf4j.LoggerFactory.getLogger(CacheAutoConfiguration.class);

  /**
   * Cache chỉ là phần tăng tốc: Redis lỗi hoặc giá trị không đọc lại được thì ghi log và coi như
   * cache miss (gọi thẳng method), không để request trả 500.
   */
  @Override
  public org.springframework.cache.interceptor.CacheErrorHandler errorHandler() {
    return new org.springframework.cache.interceptor.CacheErrorHandler() {
      @Override
      public void handleCacheGetError(RuntimeException e, org.springframework.cache.Cache cache, Object key) {
        log.warn("Đọc cache {}::{} lỗi, bỏ qua cache: {}", cache.getName(), key, e.getMessage());
        try {
          cache.evict(key);
        } catch (RuntimeException ignored) {
          // Redis không khả dụng
        }
      }

      @Override
      public void handleCachePutError(RuntimeException e, org.springframework.cache.Cache cache, Object key, Object value) {
        log.warn("Ghi cache {}::{} lỗi: {}", cache.getName(), key, e.getMessage());
      }

      @Override
      public void handleCacheEvictError(RuntimeException e, org.springframework.cache.Cache cache, Object key) {
        log.warn("Xóa cache {}::{} lỗi: {}", cache.getName(), key, e.getMessage());
      }

      @Override
      public void handleCacheClearError(RuntimeException e, org.springframework.cache.Cache cache) {
        log.warn("Xóa toàn bộ cache {} lỗi: {}", cache.getName(), e.getMessage());
      }
    };
  }

  @Bean
  @ConditionalOnMissingBean(CacheManager.class)
  public RedisCacheManager cacheManager(
      RedisConnectionFactory factory,
      @org.springframework.beans.factory.annotation.Value("${shopnova.cache.ttl:10m}") Duration ttl,
      @org.springframework.beans.factory.annotation.Value("${spring.application.name:app}") String appName) {
    RedisCacheConfiguration config =
        RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(ttl)
            .prefixCacheNameWith("shopnova:cache:" + appName + ":")
            .disableCachingNullValues()
            .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
            .serializeValuesWith(
                SerializationPair.fromSerializer(
                    GenericJacksonJsonRedisSerializer.builder().enableUnsafeDefaultTyping().build()));
    return RedisCacheManager.builder(factory).cacheDefaults(config).build();
  }
}
