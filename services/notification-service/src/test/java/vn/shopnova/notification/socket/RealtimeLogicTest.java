package vn.shopnova.notification.socket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RealtimeLogicTest {

  @Test
  void phongTheoTarget() {
    assertEquals("admin:noc", Rooms.forTarget("admins", null));
    assertEquals("user:u1", Rooms.forTarget("user", "u1"));
    assertEquals("product:p1", Rooms.forTarget("product", "p1"));
    assertNull(Rooms.forTarget("user", null));
    assertNull(Rooms.forTarget("product", " "));
    assertNull(Rooms.forTarget("everyone", "x"));
    assertNull(Rooms.forTarget(null, "x"));
  }

  @Test
  void layProductIdTuBody() {
    assertEquals("p1", RealtimeGateway.productId(Map.of("productId", "p1")));
    assertNull(RealtimeGateway.productId(Map.of()));
    assertNull(RealtimeGateway.productId(Map.of("productId", "")));
    assertNull(RealtimeGateway.productId("p1"));
    assertNull(RealtimeGateway.productId(null));
  }

  @Test
  void tokenTuPayloadAuth() {
    assertEquals("t", SocketAuth.fromAuthPayload(Map.of("token", "t")));
    assertNull(SocketAuth.fromAuthPayload(Map.of("token", "")));
    assertNull(SocketAuth.fromAuthPayload(Map.of()));
    assertNull(SocketAuth.fromAuthPayload(null));
  }

  @Test
  void kiemTraOrigin() {
    assertTrue(SocketAuth.originAllowed("http://x", List.of()));
    assertTrue(SocketAuth.originAllowed(null, List.of("http://a")));
    assertTrue(SocketAuth.originAllowed("http://a", List.of("http://a", "http://b")));
    assertFalse(SocketAuth.originAllowed("http://evil", List.of("http://a")));
  }

  @Test
  void phanTichThongDiepRedis() {
    RealtimeRedisListener l = new RealtimeRedisListener(null, JsonMapper.builder().build());
    RealtimeRedisListener.Routed r =
        l.parse("{\"target\":\"user\",\"id\":\"u1\",\"event\":\"order:updated\",\"data\":{\"total\":12.50,\"items\":[1,2]}}");
    assertEquals("user:u1", r.room());
    assertEquals("order:updated", r.event());
    Map<?, ?> data = (Map<?, ?>) r.data();
    assertEquals(new BigDecimal("12.50"), data.get("total"));
    assertEquals(List.of(1, 2), data.get("items"));

    RealtimeRedisListener.Routed admins = l.parse("{\"target\":\"admins\",\"id\":null,\"event\":\"queue:metrics\",\"data\":[]}");
    assertEquals("admin:noc", admins.room());
    assertEquals(List.of(), admins.data());

    assertNull(l.parse("{\"target\":\"user\",\"event\":\"x\"}"));
    assertNull(l.parse("{\"target\":\"admins\"}"));
    assertNull(l.parse("[1]"));
  }
}
