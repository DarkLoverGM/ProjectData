package vn.shopnova.auth.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.shopnova.auth.config.AuthProperties;

class RefreshTokenCodecTest {

  private final RefreshTokenCodec codec =
      new RefreshTokenCodec(new AuthProperties("refresh-secret-for-tests-at-least-32-bytes!!", 30));

  @Test
  void signAndVerifyRoundTrip() {
    UUID user = UUID.randomUUID();
    RefreshTokenCodec.Issued issued = codec.sign(user);
    assertThat(issued.expiresAt()).isBetween(
        Instant.now().plus(Duration.ofDays(30)).minusSeconds(5), Instant.now().plus(Duration.ofDays(30)));
    RefreshTokenCodec.Payload p = codec.verify(issued.token()).orElseThrow();
    assertThat(p.userId()).isEqualTo(user);
    assertThat(p.jti()).isEqualTo(issued.jti());
  }

  @Test
  void eachIssueHasNewJtiAndHash() {
    UUID user = UUID.randomUUID();
    RefreshTokenCodec.Issued a = codec.sign(user);
    RefreshTokenCodec.Issued b = codec.sign(user);
    assertThat(a.jti()).isNotEqualTo(b.jti());
    assertThat(RefreshTokenCodec.sha256(a.token())).hasSize(64).isNotEqualTo(RefreshTokenCodec.sha256(b.token()));
  }

  @Test
  void rejectsTokenSignedWithOtherSecretOrGarbage() {
    RefreshTokenCodec other =
        new RefreshTokenCodec(new AuthProperties("another-secret-another-secret-another!!", 30));
    String token = other.sign(UUID.randomUUID()).token();
    assertThat(codec.verify(token)).isEmpty();
    assertThat(codec.verify("not-a-jwt")).isEmpty();
    assertThat(codec.verify(null)).isEmpty();
  }

  @Test
  void sha256MatchesNodeCrypto() {
    // node -e "console.log(require('crypto').createHash('sha256').update('abc').digest('hex'))"
    assertThat(RefreshTokenCodec.sha256("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
