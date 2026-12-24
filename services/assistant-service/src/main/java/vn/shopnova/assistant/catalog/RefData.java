package vn.shopnova.assistant.catalog;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Danh mục / thương hiệu / gian hàng (dữ liệu nhỏ, đọc ở hầu hết mọi câu hỏi) giữ trong bộ nhớ
 * {@value #TTL_MS} ms (cache-aside). Ba lời gọi chạy song song. Lấy lỗi thì dùng bản cũ nếu có;
 * {@link #orEmpty()} bỏ trống phần của service bị lỗi khi chưa từng lấy được (tên lồng → null, như API Composition
 * khi service đích lỗi lúc đọc).
 */
public class RefData {

  static final long TTL_MS = 60_000;

  private static final Logger log = LoggerFactory.getLogger(RefData.class);

  private final CatalogApis apis;
  private final LongSupplier clock;
  private volatile Refs cached;
  private volatile long loadedAt;

  public RefData(CatalogApis apis) {
    this(apis, System::currentTimeMillis);
  }

  RefData(CatalogApis apis, LongSupplier clock) {
    this.apis = apis;
    this.clock = clock;
  }

  /** Dữ liệu tham chiếu; service đích lỗi và chưa có bản cũ → ném lỗi (ApiException 503). */
  public Refs get() {
    Refs c = cached;
    if (c != null && clock.getAsLong() - loadedAt < TTL_MS) return c;
    try {
      Refs fresh = load();
      cached = fresh;
      loadedAt = clock.getAsLong();
      return fresh;
    } catch (RuntimeException e) {
      if (c != null) {
        log.warn("Không làm mới được danh mục/thương hiệu/shop: {} — dùng bản cũ", e.getMessage());
        return c;
      }
      throw e;
    }
  }

  /**
   * Như {@link #get()} nhưng không ném lỗi: service nào lỗi (và chưa có bản cũ) thì phần của service đó
   * rỗng, phần còn lại vẫn dùng được (bản ghép một phần không được cache).
   */
  public Refs orEmpty() {
    try {
      return get();
    } catch (RuntimeException e) {
      log.warn("Không lấy đủ danh mục/thương hiệu/shop: {} — bỏ trống phần bị lỗi", e.getMessage());
      try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
        Future<List<Refs.Category>> cats = exec.submit(apis::categories);
        Future<List<Refs.Brand>> brands = exec.submit(apis::brands);
        Future<List<Refs.Shop>> shops = exec.submit(apis::shops);
        return new Refs(soft(cats), soft(brands), soft(shops));
      }
    }
  }

  private Refs load() {
    try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
      Future<List<Refs.Category>> cats = exec.submit(apis::categories);
      Future<List<Refs.Brand>> brands = exec.submit(apis::brands);
      Future<List<Refs.Shop>> shops = exec.submit(apis::shops);
      return new Refs(await(cats), await(brands), await(shops));
    }
  }

  private static <T> List<T> soft(Future<List<T>> f) {
    try {
      return await(f);
    } catch (RuntimeException e) {
      return List.of();
    }
  }

  private static <T> T await(Future<T> f) {
    try {
      return f.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    } catch (java.util.concurrent.ExecutionException e) {
      if (e.getCause() instanceof RuntimeException re) throw re;
      throw new IllegalStateException(e.getCause());
    }
  }
}
