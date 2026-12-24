package vn.shopnova.common.web;

/**
 * Tham số phân trang chuẩn (page ≥ 1, 1 ≤ limit ≤ 100, mặc định 1/20) như PaginationQueryDto.
 * Dùng trong controller: {@code PageQuery.of(page, limit)} hoặc làm field của query object.
 */
public record PageQuery(int page, int limit) {

  public PageQuery {
    if (page < 1) throw vn.shopnova.common.error.ApiException.badRequest("page must not be less than 1");
    if (limit < 1) throw vn.shopnova.common.error.ApiException.badRequest("limit must not be less than 1");
    if (limit > 100) throw vn.shopnova.common.error.ApiException.badRequest("limit must not be greater than 100");
  }

  public static PageQuery of(Integer page, Integer limit) {
    return new PageQuery(page == null ? 1 : page, limit == null ? 20 : limit);
  }

  public int skip() {
    return (page - 1) * limit;
  }

  /** Spring Data PageRequest tương ứng (offset = skip, size = limit). */
  public org.springframework.data.domain.Pageable pageable(org.springframework.data.domain.Sort sort) {
    return new OffsetPageable(skip(), limit, sort);
  }
}
