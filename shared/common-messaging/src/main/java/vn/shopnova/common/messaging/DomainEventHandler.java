package vn.shopnova.common.messaging;

import java.util.Set;

/**
 * Bean xử lý sự kiện miền. Mỗi sự kiện được giao cho mỗi service (consumer group = tên service)
 * ít nhất một lần; consumer tự bỏ qua sự kiện đã xử lý thành công (bảng processed_event),
 * và gọi {@link #handle} trong một transaction DB nếu service có DataSource.
 * Ném exception = chưa xử lý xong, sự kiện sẽ được giao lại sau.
 */
public interface DomainEventHandler {

  /** Các loại sự kiện quan tâm, vd {@code Set.of("order.placed")}. */
  Set<String> eventTypes();

  void handle(DomainEvent event) throws Exception;
}
