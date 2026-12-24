package vn.shopnova.assistant.chat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trạng thái dùng chung giữa các công cụ trong 1 cuộc chat: user hiện tại, sản phẩm đã tra cứu
 * (để hiện thẻ) và các thao tác đề xuất. Các công cụ trong 1 lượt chạy song song nên mọi truy cập
 * phải đồng bộ trên chính đối tượng này.
 */
public final class ToolContext {

  public static final int MAX_ACTIONS = 4;

  private final String userId;
  private final Map<String, ProductCard> collected = new LinkedHashMap<>();
  private final List<Map<String, Object>> actions = new ArrayList<>();

  public ToolContext(String userId) {
    this.userId = userId;
  }

  /** null nếu chưa đăng nhập */
  public String userId() {
    return userId;
  }

  public synchronized void collect(ProductCard card) {
    collected.put(card.id(), card);
  }

  public synchronized List<ProductCard> collected() {
    return new ArrayList<>(collected.values());
  }

  public synchronized List<Map<String, Object>> actions() {
    return Collections.unmodifiableList(new ArrayList<>(actions));
  }

  public synchronized int actionCount() {
    return actions.size();
  }

  public synchronized boolean hasAction(String type) {
    return actions.stream().anyMatch(a -> type.equals(a.get("type")));
  }

  /** Thêm thao tác nếu chưa có thao tác giống hệt (bỏ qua label). */
  public synchronized void addAction(Map<String, Object> action) {
    Map<String, Object> key = new LinkedHashMap<>(action);
    key.remove("label");
    for (Map<String, Object> a : actions) {
      Map<String, Object> k = new LinkedHashMap<>(a);
      k.remove("label");
      if (k.equals(key)) return;
    }
    actions.add(action);
  }
}
