package vn.shopnova.chat.client;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vn.shopnova.common.error.ApiException;

/** Tiện ích gom id và "đọc mềm" khi service khác lỗi. */
public final class Lookups {
  private static final Logger log = LoggerFactory.getLogger(Lookups.class);

  private Lookups() {}

  public static Set<UUID> distinct(Collection<UUID> ids) {
    Set<UUID> out = new LinkedHashSet<>();
    for (UUID id : ids) if (id != null) out.add(id);
    return out;
  }

  /**
   * Chỉ ĐỌC dữ liệu lồng: service khác lỗi (503, timeout...) thì trả map rỗng — field lồng để null,
   * response vẫn trả về (docs/CONTRACTS.md §2).
   */
  public static <K, V> Map<K, V> soft(String what, Supplier<Map<K, V>> call) {
    try {
      return call.get();
    } catch (ApiException e) {
      log.warn("Không lấy được {}: {}", what, e.getMessage());
      return Map.of();
    }
  }
}
