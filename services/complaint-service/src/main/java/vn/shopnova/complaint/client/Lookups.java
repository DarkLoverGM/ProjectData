package vn.shopnova.complaint.client;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vn.shopnova.common.error.ApiException;

/** Tiện ích gom id, gọi song song (virtual thread) và "đọc mềm" khi service khác lỗi. */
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

  /**
   * Gọi {@code fetch} song song cho từng id khác nhau; kết quả null (vd 404) bị bỏ qua.
   * Lỗi khác (503, ...) được ném lại nguyên vẹn.
   */
  public static <T> Map<UUID, T> parallel(Collection<UUID> ids, Function<UUID, T> fetch) {
    Set<UUID> keys = distinct(ids);
    Map<UUID, T> out = new LinkedHashMap<>();
    if (keys.isEmpty()) return out;
    if (keys.size() == 1) {
      UUID id = keys.iterator().next();
      T v = fetch.apply(id);
      if (v != null) out.put(id, v);
      return out;
    }
    try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
      Map<UUID, Future<T>> futures = new LinkedHashMap<>();
      for (UUID id : keys) futures.put(id, exec.submit(() -> fetch.apply(id)));
      for (Map.Entry<UUID, Future<T>> e : futures.entrySet()) {
        T v = join(e.getValue());
        if (v != null) out.put(e.getKey(), v);
      }
    }
    return out;
  }

  private static <T> T join(Future<T> f) {
    try {
      return f.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw ApiException.serviceUnavailable("Yêu cầu bị gián đoạn, vui lòng thử lại sau.");
    } catch (java.util.concurrent.ExecutionException | CompletionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof RuntimeException re) throw re;
      throw new IllegalStateException(cause);
    }
  }
}
