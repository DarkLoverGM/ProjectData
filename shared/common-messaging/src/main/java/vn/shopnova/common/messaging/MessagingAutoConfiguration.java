package vn.shopnova.common.messaging;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Tự cấu hình: RealtimePublisher + StreamEventConsumer cho mọi service; OutboxEventPublisher +
 * OutboxRelay + bảng outbox_event / processed_event cho service có JDBC.
 */
@AutoConfiguration
@EnableScheduling
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingAutoConfiguration {

  @Bean
  public RealtimePublisher realtimePublisher(
      StringRedisTemplate redis, ObjectMapper mapper, MessagingProperties props) {
    return new RealtimePublisher(redis, mapper, props.realtimeChannel());
  }

  @Bean
  public StreamEventConsumer streamEventConsumer(
      StringRedisTemplate redis,
      ObjectMapper mapper,
      MessagingProperties props,
      List<DomainEventHandler> handlers,
      ObjectProvider<EventHandlingStrategy> strategy,
      @Value("${spring.application.name}") String appName) {
    return new StreamEventConsumer(
        redis, mapper, props, appName, handlers,
        strategy.getIfAvailable(() -> EventHandlingStrategy.DIRECT));
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "org.springframework.jdbc.core.JdbcTemplate")
  static class OutboxConfiguration {

    @Bean
    @Order(0)
    public ApplicationRunner messagingSchemaInitializer(JdbcTemplate jdbc) {
      return args -> createTables(jdbc);
    }

    static void createTables(JdbcTemplate jdbc) {
      jdbc.execute(
          "CREATE TABLE IF NOT EXISTS outbox_event ("
              + " id uuid PRIMARY KEY, type varchar(100) NOT NULL, payload jsonb NOT NULL,"
              + " created_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz NULL)");
      jdbc.execute(
          "CREATE INDEX IF NOT EXISTS idx_outbox_unpublished ON outbox_event (created_at)"
              + " WHERE published_at IS NULL");
      jdbc.execute(
          "CREATE TABLE IF NOT EXISTS processed_event ("
              + " event_id uuid NOT NULL, handler varchar(200) NOT NULL,"
              + " processed_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (event_id, handler))");
    }

    @Bean
    public OutboxEventPublisher outboxEventPublisher(JdbcTemplate jdbc, ObjectMapper mapper) {
      // Bảo đảm bảng tồn tại ngay cả khi publish được gọi trong lúc khởi động
      createTables(jdbc);
      return new OutboxEventPublisher(jdbc, mapper);
    }

    @Bean
    public EventHandlingStrategy jdbcEventHandlingStrategy(
        JdbcTemplate jdbc, PlatformTransactionManager txm) {
      return new JdbcEventHandlingStrategy(jdbc, new TransactionTemplate(txm));
    }

    @Bean
    public OutboxRelay outboxRelay(
        JdbcTemplate jdbc,
        PlatformTransactionManager txm,
        StringRedisTemplate redis,
        MessagingProperties props,
        @Value("${spring.application.name}") String appName) {
      return new OutboxRelay(jdbc, new TransactionTemplate(txm), redis, props, appName);
    }
  }
}
