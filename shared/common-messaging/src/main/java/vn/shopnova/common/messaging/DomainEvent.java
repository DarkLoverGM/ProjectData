package vn.shopnova.common.messaging;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

/**
 * Sự kiện miền chạy giữa các service qua Redis Stream {@code shopnova:events}.
 *
 * @param id mã sự kiện (UUID, dùng để chống xử lý trùng)
 * @param type tên sự kiện, vd {@code order.placed} (xem docs/CONTRACTS.md)
 * @param source service phát sự kiện
 * @param payload nội dung JSON
 */
public record DomainEvent(String id, String type, String source, Instant occurredAt, JsonNode payload) {

  public <T> T payloadAs(tools.jackson.databind.ObjectMapper mapper, Class<T> type) {
    return mapper.treeToValue(payload, type);
  }
}
