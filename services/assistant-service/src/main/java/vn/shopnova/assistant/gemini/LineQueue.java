package vn.shopnova.assistant.gemini;

import java.io.IOException;
import java.util.concurrent.Flow;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Nhận từng dòng body (Flow.Subscriber của HttpClient) vào hàng đợi để luồng xử lý đọc dần.
 * {@link #cancel()} hủy subscription và đánh thức ngay luồng đang chờ đọc (khác với đóng
 * InputStream, không chắc đánh thức được lệnh read đang chặn).
 */
public final class LineQueue implements Flow.Subscriber<String>, LineSource {

  private static final Object EOF = new Object();
  private static final Object CANCELLED = new Object();

  private final LinkedBlockingQueue<Object> queue = new LinkedBlockingQueue<>();
  private volatile Flow.Subscription subscription;
  private volatile boolean cancelled;

  @Override
  public void onSubscribe(Flow.Subscription s) {
    subscription = s;
    if (cancelled) s.cancel();
    else s.request(Long.MAX_VALUE);
  }

  @Override
  public void onNext(String line) {
    queue.add(line);
  }

  @Override
  public void onError(Throwable t) {
    queue.add(t);
  }

  @Override
  public void onComplete() {
    queue.add(EOF);
  }

  /** Cho test / nguồn khác: đẩy dòng vào. */
  public void push(String line) {
    onNext(line);
  }

  public void complete() {
    onComplete();
  }

  public void cancel() {
    cancelled = true;
    Flow.Subscription s = subscription;
    if (s != null) s.cancel();
    queue.add(CANCELLED);
  }

  @Override
  public String readLine() throws IOException {
    Object o;
    try {
      o = queue.take();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("interrupted", e);
    }
    if (o == EOF) {
      queue.add(EOF);
      return null;
    }
    if (o == CANCELLED) {
      queue.add(CANCELLED);
      throw new IOException("cancelled");
    }
    if (o instanceof Throwable t) {
      queue.add(t);
      throw t instanceof IOException io ? io : new IOException(t.getMessage(), t);
    }
    return (String) o;
  }
}
