package vn.shopnova.assistant.gemini;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Tín hiệu hủy 1 request tới Gemini (tương đương AbortController): hết giờ, thua hedging, client ngắt. */
public final class Cancellation {

  private volatile boolean cancelled;
  private final List<Runnable> actions = new CopyOnWriteArrayList<>();

  /** Đăng ký việc cần làm khi hủy (đóng kết nối...). Đã hủy rồi thì chạy ngay. Có thể chạy 2 lần. */
  public void onCancel(Runnable action) {
    actions.add(action);
    if (cancelled) run(action);
  }

  public void cancel() {
    synchronized (this) {
      if (cancelled) return;
      cancelled = true;
    }
    for (Runnable a : actions) run(a);
  }

  public boolean isCancelled() {
    return cancelled;
  }

  private static void run(Runnable a) {
    try {
      a.run();
    } catch (RuntimeException ignored) {
      // dọn dẹp best-effort
    }
  }
}
