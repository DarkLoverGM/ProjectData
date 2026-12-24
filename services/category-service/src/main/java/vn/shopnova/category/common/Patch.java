package vn.shopnova.category.common;

import java.util.Optional;

/**
 * Trường {@code Optional<T>} trong DTO PATCH: {@code null} = không gửi, {@code Optional.empty()} =
 * gửi {@code null} (xóa giá trị), {@code Optional.of(v)} = gửi giá trị — giống `undefined` / `null`
 * bên NestJS.
 */
public final class Patch {
  private Patch() {}

  public static boolean present(Optional<?> o) {
    return o != null;
  }

  public static <T> T value(Optional<T> o) {
    return o == null ? null : o.orElse(null);
  }
}
