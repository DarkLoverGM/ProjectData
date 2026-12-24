package vn.shopnova.notification.socket;

import com.corundumstudio.socketio.HandshakeData;
import java.util.Map;
import vn.shopnova.common.auth.JwtTokenService;

/** Lấy token theo thứ tự như NestJS: {@code auth.token} → {@code Authorization: Bearer} → {@code ?token=}. */
public final class SocketAuth {
  private SocketAuth() {}

  /** Token trong payload CONNECT của Socket.IO v4 ({@code io(url, { auth: { token } })}). */
  public static String fromAuthPayload(Object auth) {
    if (auth instanceof Map<?, ?> m && m.get("token") instanceof String s && !s.isBlank()) return s;
    return null;
  }

  public static String fromHandshake(HandshakeData hs) {
    if (hs == null) return null;
    String token = fromAuthPayload(hs.getAuthToken());
    if (token != null) return token;
    if (hs.getHttpHeaders() != null) {
      token = JwtTokenService.extractBearer(hs.getHttpHeaders().get("Authorization"));
      if (token != null) return token;
    }
    String q = hs.getSingleUrlParam("token");
    return q == null || q.isBlank() ? null : q;
  }

  /** Origin có được phép không; danh sách rỗng = cho mọi origin. Request không có Origin luôn được phép. */
  public static boolean originAllowed(String origin, java.util.List<String> allowed) {
    if (origin == null || origin.isBlank() || allowed.isEmpty()) return true;
    return allowed.contains(origin);
  }
}
