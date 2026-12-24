package vn.shopnova.common.messaging;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Gửi sự kiện realtime (Socket.IO) qua Redis Pub/Sub tới realtime-service — thay cho
 * RealtimeGateway.emitToUser / emitToAdmins / emitToProduct bên NestJS.
 * Gọi trong transaction thì chỉ phát sau khi commit. Mất Redis thì chỉ ghi log (realtime là best-effort).
 *
 * <p>Thông điệp: {@code {"target":"user|admins|product","id":"...","event":"order:updated","data":{...}}}
 */
public class RealtimePublisher {

  private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

  private final StringRedisTemplate redis;
  private final ObjectMapper mapper;
  private final String channel;

  public RealtimePublisher(StringRedisTemplate redis, ObjectMapper mapper, String channel) {
    this.redis = redis;
    this.mapper = mapper;
    this.channel = channel;
  }

  public void toUser(String userId, String event, Object data) {
    if (userId != null) send("user", userId, event, data);
  }

  public void toAdmins(String event, Object data) {
    send("admins", null, event, data);
  }

  public void toProduct(String productId, String event, Object data) {
    if (productId != null) send("product", productId, event, data);
  }

  private void send(String target, String id, String event, Object data) {
    Map<String, Object> msg = new LinkedHashMap<>();
    msg.put("target", target);
    msg.put("id", id);
    msg.put("event", event);
    msg.put("data", data);
    final String json;
    try {
      json = mapper.writeValueAsString(msg);
    } catch (RuntimeException e) {
      log.warn("Không serialize được sự kiện realtime {}: {}", event, e.getMessage());
      return;
    }
    Runnable publish = () -> {
      try {
        redis.convertAndSend(channel, json);
      } catch (RuntimeException e) {
        log.warn("Không phát được sự kiện realtime {}: {}", event, e.getMessage());
      }
    };
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          publish.run();
        }
      });
    } else {
      publish.run();
    }
  }
}
