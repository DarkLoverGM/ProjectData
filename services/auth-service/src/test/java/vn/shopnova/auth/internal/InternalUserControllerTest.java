package vn.shopnova.auth.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InternalUserControllerTest {

  @Test
  void parseSkipsInvalidNullAndDuplicateIds() {
    UUID a = UUID.randomUUID();
    var req =
        new InternalUserController.IdsRequest(Arrays.asList(a.toString(), "abc", null, a.toString()));
    assertThat(InternalUserController.parse(req)).containsExactly(a);
  }

  @Test
  void parseHandlesMissingBody() {
    assertThat(InternalUserController.parse(null)).isEmpty();
    assertThat(InternalUserController.parse(new InternalUserController.IdsRequest(null))).isEmpty();
    assertThat(InternalUserController.parse(new InternalUserController.IdsRequest(List.of()))).isEmpty();
  }
}
