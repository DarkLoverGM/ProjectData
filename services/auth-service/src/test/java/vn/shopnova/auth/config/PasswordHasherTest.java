package vn.shopnova.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

  private final PasswordHasher hasher = new PasswordHasher();

  @Test
  void verifiesHashesProducedByBcryptjs() {
    // bcryptjs.hashSync('secret123', 10)
    String nodeHash = "$2b$10$PwBZvLRICKy4YFmQdc/QLOlABNHtRQZYvDRgz0bWa3kcxcHD1gvm6";
    assertThat(hasher.matches("secret123", nodeHash)).isTrue();
    assertThat(hasher.matches("secret124", nodeHash)).isFalse();
  }

  @Test
  void longMultibytePasswordTruncatedAt72BytesLikeBcryptjs() {
    // bcryptjs.hashSync('mậtkhẩu'.repeat(12), 10) — 120+ byte UTF-8
    String nodeHash = "$2b$10$zX4kjvoJJbPi.u9KEUNlrObvo9hUeJCAlmEBsF0avi1F/vkCYcCFy";
    assertThat(hasher.matches("mậtkhẩu".repeat(12), nodeHash)).isTrue();
  }

  @Test
  void hashUses2bCost10() {
    String h = hasher.hash("secret123");
    assertThat(h).startsWith("$2b$10$");
    assertThat(hasher.matches("secret123", h)).isTrue();
    assertThat(hasher.matches("x", null)).isFalse();
  }
}
