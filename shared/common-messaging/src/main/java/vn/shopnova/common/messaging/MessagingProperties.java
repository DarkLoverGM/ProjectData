package vn.shopnova.common.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "shopnova.messaging")
public record MessagingProperties(
    String stream, String realtimeChannel, Long relayIntervalMs, Boolean consumerEnabled) {
  public MessagingProperties {
    if (stream == null || stream.isBlank()) stream = "shopnova:events";
    if (realtimeChannel == null || realtimeChannel.isBlank()) realtimeChannel = "shopnova:realtime";
    if (relayIntervalMs == null) relayIntervalMs = 500L;
    if (consumerEnabled == null) consumerEnabled = true;
  }
}
