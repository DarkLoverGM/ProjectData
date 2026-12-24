package vn.shopnova.common.messaging;

/**
 * Cách chạy một handler cho một sự kiện. Service có DB dùng {@link JdbcEventHandlingStrategy}
 * (transaction + bảng processed_event chống trùng); service không có DB chạy thẳng.
 */
public interface EventHandlingStrategy {

  void run(DomainEventHandler handler, DomainEvent event) throws Exception;

  EventHandlingStrategy DIRECT = DomainEventHandler::handle;
}
