package vn.shopnova.chat.common;

import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** Chuyển dữ liệu của service khác sang đúng hình dạng NestJS ChatService trả ra. */
public final class UserViews {
  private UserViews() {}

  /** sanitizeUser của ChatService: chỉ id, username, displayName, avatarUrl, role. */
  public static ObjectNode chatUser(JsonNode user) {
    return pick(user, List.of("id", "username", "displayName", "avatarUrl", "role"));
  }

  /** Giữ các field được liệt kê (thiếu thì null) — dùng cho shop/product trong hội thoại. */
  public static ObjectNode pick(JsonNode node, List<String> fields) {
    if (node == null || !node.isObject()) return null;
    ObjectNode out = JsonNodeFactory.instance.objectNode();
    for (String f : fields) {
      out.set(f, node.has(f) ? node.get(f) : JsonNodeFactory.instance.nullNode());
    }
    return out;
  }
}
