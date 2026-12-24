package vn.shopnova.common.web;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Pageable theo offset/limit (page của PageQuery bắt đầu từ 1). */
record OffsetPageable(long offset, int limit, Sort sort) implements Pageable {

  @Override
  public int getPageNumber() {
    return (int) (offset / limit);
  }

  @Override
  public int getPageSize() {
    return limit;
  }

  @Override
  public long getOffset() {
    return offset;
  }

  @Override
  public Sort getSort() {
    return sort == null ? Sort.unsorted() : sort;
  }

  @Override
  public Pageable next() {
    return new OffsetPageable(offset + limit, limit, sort);
  }

  @Override
  public Pageable previousOrFirst() {
    return hasPrevious() ? new OffsetPageable(Math.max(0, offset - limit), limit, sort) : first();
  }

  @Override
  public Pageable first() {
    return new OffsetPageable(0, limit, sort);
  }

  @Override
  public Pageable withPage(int pageNumber) {
    return new OffsetPageable((long) pageNumber * limit, limit, sort);
  }

  @Override
  public boolean hasPrevious() {
    return offset >= limit;
  }
}
