package vn.shopnova.notification.socket;

import com.corundumstudio.socketio.AckRequest;
import com.corundumstudio.socketio.AuthTokenResult;
import com.corundumstudio.socketio.AuthorizationResult;
import com.corundumstudio.socketio.Configuration;
import com.corundumstudio.socketio.SocketConfig;
import com.corundumstudio.socketio.SocketIOClient;
import com.corundumstudio.socketio.SocketIOServer;
import com.corundumstudio.socketio.Transport;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.JwtTokenService;
import vn.shopnova.common.auth.Roles;

/**
 * Socket.IO server (netty-socketio, Engine.IO v4 / Socket.IO v4) — bản Java của realtime.gateway.ts.
 *
 * <ul>
 *   <li>Kết nối: token hợp lệ → vào phòng {@code user:{id}}, admin/staff vào thêm {@code admin:noc};
 *       không có / sai token → vẫn kết nối dạng khách.
 *   <li>{@code product:subscribe} / {@code product:unsubscribe} {@code {productId}} → ack {@code {data:true}}.
 *   <li>{@link #emit} được {@link RealtimeRedisListener} gọi khi có thông điệp Redis Pub/Sub.
 * </ul>
 */
@Component
public class RealtimeGateway implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(RealtimeGateway.class);
  static final String USER_KEY = "userId";

  private final JwtTokenService jwt;
  private final RealtimeProperties props;
  private SocketIOServer server;
  private volatile boolean running;

  public RealtimeGateway(JwtTokenService jwt, RealtimeProperties props) {
    this.jwt = jwt;
    this.props = props;
  }

  Configuration buildConfiguration() {
    Configuration cfg = new Configuration();
    cfg.setHostname(props.socketHost());
    cfg.setPort(props.socketPort());
    cfg.setContext("/socket.io");
    cfg.setTransports(Transport.WEBSOCKET, Transport.POLLING);
    cfg.setPingInterval(props.pingIntervalMs());
    cfg.setPingTimeout(props.pingTimeoutMs());
    cfg.setRandomSession(true);
    // Giữ field null trong payload như JSON.stringify của Socket.IO bên NestJS
    cfg.setJsonSupport(new NullKeepingJsonSupport());
    // origin = null: netty-socketio phản hồi lại đúng Origin của request kèm
    // Access-Control-Allow-Credentials: true; origin không nằm trong CORS_ORIGIN bị chặn ở bước handshake.
    cfg.setOrigin(null);
    cfg.setAllowHeaders("Authorization, Content-Type");
    cfg.setAuthorizationListener(
        hs -> {
          String origin = hs.getHttpHeaders() == null ? null : hs.getHttpHeaders().get("Origin");
          if (!SocketAuth.originAllowed(origin, props.allowedOrigins())) {
            log.debug("Từ chối Socket.IO handshake từ origin {}", origin);
            return AuthorizationResult.FAILED_AUTHORIZATION;
          }
          // Khách vẫn được kết nối; danh tính gắn ở bước CONNECT
          return AuthorizationResult.SUCCESSFUL_AUTHORIZATION;
        });
    SocketConfig socket = new SocketConfig();
    socket.setReuseAddress(true);
    cfg.setSocketConfig(socket);
    return cfg;
  }

  @Override
  public void start() {
    server = new SocketIOServer(buildConfiguration());

    // Socket.IO v4: payload `auth` của gói CONNECT. Luôn cho qua (token sai = khách).
    server
        .getNamespace("")
        .addAuthTokenListener(
            (auth, client) -> {
              String token = SocketAuth.fromAuthPayload(auth);
              if (token != null) authenticate(client, token);
              return AuthTokenResult.AuthTokenResultSuccess;
            });

    server.addConnectListener(
        client -> {
          if (client.get(USER_KEY) == null) {
            String token = SocketAuth.fromHandshake(client.getHandshakeData());
            if (token != null) authenticate(client, token);
          }
          log.debug(
              "WS connected: {} ({})",
              client.getSessionId(),
              Optional.ofNullable(client.<String>get("username")).orElse("guest"));
        });
    server.addDisconnectListener(client -> log.debug("WS disconnected: {}", client.getSessionId()));

    server.addEventListener(
        "product:subscribe",
        Object.class,
        (client, body, ack) -> {
          String productId = productId(body);
          if (productId == null) {
            sendAck(ack, Map.of("error", "Thiếu productId"));
            return;
          }
          client.joinRoom(Rooms.product(productId));
          sendAck(ack, Map.of("data", true));
        });
    server.addEventListener(
        "product:unsubscribe",
        Object.class,
        (client, body, ack) -> {
          String productId = productId(body);
          if (productId != null) client.leaveRoom(Rooms.product(productId));
          sendAck(ack, Map.of("data", true));
        });

    server.start();
    running = true;
    log.info("Socket.IO server lắng nghe tại {}:{}{}", props.socketHost(), props.socketPort(), "/socket.io");
  }

  /** Xác thực token; hợp lệ thì gắn user và vào phòng tương ứng (idempotent). */
  void authenticate(SocketIOClient client, String token) {
    Optional<AuthUser> user = jwt.verify(token);
    if (user.isEmpty()) return; // Token hết hạn hoặc không hợp lệ -> vẫn cho kết nối dạng khách
    AuthUser u = user.get();
    client.set(USER_KEY, u.id());
    if (u.username() != null) client.set("username", u.username());
    client.set("role", u.role());
    client.joinRoom(Rooms.user(u.id()));
    if (u.hasRole(Roles.ADMIN, Roles.STAFF)) client.joinRoom(Rooms.ADMIN_NOC);
  }

  static String productId(Object body) {
    if (body instanceof Map<?, ?> m) {
      Object v = m.get("productId");
      if (v == null) return null;
      String s = v.toString();
      return s.isEmpty() ? null : s;
    }
    return null;
  }

  private static void sendAck(AckRequest ack, Object data) {
    if (ack != null && ack.isAckRequested()) ack.sendAckData(data);
  }

  /** Phát sự kiện tới 1 phòng. */
  public void emit(String room, String event, Object data) {
    SocketIOServer s = server;
    if (s == null || !running) return;
    s.getRoomOperations(room).sendEvent(event, data);
  }

  @Override
  public void stop() {
    running = false;
    if (server != null) server.stop();
  }

  @Override
  public boolean isRunning() {
    return running;
  }
}
