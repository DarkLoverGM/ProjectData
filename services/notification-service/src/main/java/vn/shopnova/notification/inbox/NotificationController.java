package vn.shopnova.notification.inbox;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;

/** Thông báo của user hiện tại (tạo từ sự kiện đơn hàng nhận qua Redis Stream shopnova:events). */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

  private final NotificationStore store;

  public NotificationController(NotificationStore store) {
    this.store = store;
  }

  @GetMapping
  public Map<String, Object> mine(@CurrentUser AuthUser user) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("unread", store.unread(user.id()));
    out.put("items", store.list(user.id()));
    return out;
  }

  @PatchMapping("/read-all")
  public Map<String, Object> readAll(@CurrentUser AuthUser user) {
    store.markAllRead(user.id());
    return Map.of("unread", 0);
  }
}
