package vn.shopnova.product.events;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Đọc trường trong payload sự kiện. */
final class Payloads {
  private Payloads() {}

  static UUID uuid(JsonNode node, String field) {
    JsonNode v = node.path(field);
    if (v.isMissingNode() || v.isNull() || v.asString().isBlank()) return null;
    return UUID.fromString(v.asString());
  }
}
