package vn.shopnova.order.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;

class PowChallengeTest {

  static final long ISSUED = 1_000_000L;

  static PowChallenge challenge(int difficulty) {
    return new PowChallenge("c1", "u1", "abcdef0123456789", difficulty, ISSUED, ISSUED + 120_000, 800);
  }

  /** Giải giống frontend/lib/pow.ts: nonce tăng dần tới khi hash có đủ số 0 đầu. */
  static String solve(PowChallenge c) {
    String prefix = "0".repeat(c.difficulty());
    for (long n = 0; ; n++) {
      if (PowChallenge.hash(c.salt(), Long.toString(n)).startsWith(prefix)) return Long.toString(n);
    }
  }

  @Test
  void hashIsSha256OfSaltColonNonce() {
    // echo -n "abc:1" | sha256sum
    assertThat(PowChallenge.hash("abc", "1")).isEqualTo("bfcf0b9cbe9d8208b2cddd9a01c31a9a60698a106a0e4fc1664233a15f16acec");
  }

  @Test
  void acceptsValidSolution() {
    PowChallenge c = challenge(3);
    String nonce = solve(c);
    assertThatCode(() -> c.verify("u1", nonce, ISSUED + 1_000)).doesNotThrowAnyException();
  }

  @Test
  void rejectsWrongUserTooFastExpiredAndBadNonce() {
    PowChallenge c = challenge(3);
    String nonce = solve(c);
    assertThatThrownBy(() -> c.verify("u2", nonce, ISSUED + 1_000)).hasMessage("Phiên xác thực PoW không hợp lệ");
    assertThatThrownBy(() -> c.verify("u1", nonce, ISSUED + 100))
        .hasMessage("Thao tác nhanh bất thường (nghi ngờ bot). Vui lòng thử lại.");
    assertThatThrownBy(() -> c.verify("u1", nonce, ISSUED + 120_001))
        .hasMessage("Phiên xác thực PoW đã hết hạn, vui lòng thử lại");

    String bad = PowChallenge.hash(c.salt(), "x").startsWith("000") ? "y" : "x";
    assertThatThrownBy(() -> c.verify("u1", bad, ISSUED + 1_000)).hasMessage("Lời giải Proof-of-Work không hợp lệ");
  }
}
