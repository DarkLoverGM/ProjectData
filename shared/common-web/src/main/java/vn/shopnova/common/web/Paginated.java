package vn.shopnova.common.web;

import java.util.List;
import java.util.function.Function;

/** {@code { items, page, limit, total, hasMore }} — cùng định dạng hàm paginate() bên NestJS. */
public record Paginated<T>(List<T> items, int page, int limit, long total, boolean hasMore) {

  public static <T> Paginated<T> of(List<T> items, long total, PageQuery q) {
    return new Paginated<>(items, q.page(), q.limit(), total, (long) q.page() * q.limit() < total);
  }

  public static <T> Paginated<T> empty(PageQuery q) {
    return of(List.of(), 0, q);
  }

  public <R> Paginated<R> map(Function<T, R> fn) {
    return new Paginated<>(items.stream().map(fn).toList(), page, limit, total, hasMore);
  }
}
