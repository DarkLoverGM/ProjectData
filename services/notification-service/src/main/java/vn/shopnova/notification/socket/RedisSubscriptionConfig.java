package vn.shopnova.notification.socket;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import vn.shopnova.common.messaging.MessagingProperties;

@Configuration(proxyBeanMethods = false)
/** Nghe kênh Pub/Sub realtime (MessagingProperties do common-messaging bật sẵn). */
public class RedisSubscriptionConfig {

  @Bean
  public RedisMessageListenerContainer realtimeListenerContainer(
      RedisConnectionFactory factory, RealtimeRedisListener listener, MessagingProperties props) {
    RedisMessageListenerContainer container = new RedisMessageListenerContainer();
    container.setConnectionFactory(factory);
    container.addMessageListener(listener, new ChannelTopic(props.realtimeChannel()));
    return container;
  }
}
