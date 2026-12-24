package vn.shopnova.auth.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.auth.user.User;

class RegisteredPayloadTest {

  @Test
  void userRegisteredPayloadMatchesContract() {
    User u = new User();
    UUID id = UUID.randomUUID();
    u.setId(id);
    u.setEmail("a@b.vn");
    u.setDisplayName("An");
    Map<String, Object> p = AuthService.registeredPayload(u);
    assertThat(p).containsOnlyKeys("userId", "email", "displayName");
    assertThat(p.get("userId")).isEqualTo(id.toString());
    assertThat(p.get("email")).isEqualTo("a@b.vn");
    assertThat(p.get("displayName")).isEqualTo("An");
  }
}
