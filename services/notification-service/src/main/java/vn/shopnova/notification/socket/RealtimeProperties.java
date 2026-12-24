package vn.shopnova.notification.socket;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param socketHost địa chỉ bind của Socket.IO (env SOCKET_HOST, mặc định 0.0.0.0)
 * @param socketPort cổng Socket.IO (env SOCKET_PORT, mặc định 9092)
 * @param corsOrigin danh sách origin cho phép, phân tách dấu phẩy (env CORS_ORIGIN);
 *     rỗng = cho mọi origin (giống {@code origin: true} bên NestJS)
 */
@ConfigurationProperties(prefix = "shopnova.realtime")
public record RealtimeProperties(
    String socketHost, Integer socketPort, String corsOrigin, Integer pingIntervalMs, Integer pingTimeoutMs) {
  public RealtimeProperties {
    if (socketHost == null || socketHost.isBlank()) socketHost = "0.0.0.0";
    if (socketPort == null) socketPort = 9092;
    // Mặc định của socket.io v4: pingInterval 25s, pingTimeout 20s
    if (pingIntervalMs == null) pingIntervalMs = 25_000;
    if (pingTimeoutMs == null) pingTimeoutMs = 20_000;
  }

  public List<String> allowedOrigins() {
    if (corsOrigin == null || corsOrigin.isBlank()) return List.of();
    return Arrays.stream(corsOrigin.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
  }
}
