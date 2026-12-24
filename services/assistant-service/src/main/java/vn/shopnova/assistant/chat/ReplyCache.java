package vn.shopnova.assistant.chat;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** Cache câu trả lời cho câu hỏi chung (1 lượt, không dùng dữ liệu cá nhân): TTL + số mục tối đa. */
final class ReplyCache {

  record Reply(String reply, java.util.List<ProductCard> products, java.util.List<Map<String, Object>> actions) {}

  private record Entry(long at, Reply value) {}

  private final long ttlMs;
  private final int max;
  private final LongSupplier clock;
  private final Map<String, Entry> map = new LinkedHashMap<>();

  ReplyCache(long ttlMs, int max, LongSupplier clock) {
    this.ttlMs = ttlMs;
    this.max = max;
    this.clock = clock;
  }

  synchronized Reply get(String key) {
    Entry e = map.get(key);
    return e != null && clock.getAsLong() - e.at() < ttlMs ? e.value() : null;
  }

  synchronized void put(String key, Reply value) {
    if (map.size() >= max && !map.containsKey(key)) {
      Iterator<String> it = map.keySet().iterator();
      if (it.hasNext()) {
        it.next();
        it.remove();
      }
    }
    map.put(key, new Entry(clock.getAsLong(), value));
  }
}
