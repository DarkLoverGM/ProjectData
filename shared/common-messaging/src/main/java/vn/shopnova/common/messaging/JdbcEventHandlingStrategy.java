package vn.shopnova.common.messaging;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Chạy handler trong transaction, kèm bản ghi processed_event để không xử lý trùng một sự kiện. */
public class JdbcEventHandlingStrategy implements EventHandlingStrategy {

  private final JdbcTemplate jdbc;
  private final TransactionTemplate tx;

  public JdbcEventHandlingStrategy(JdbcTemplate jdbc, TransactionTemplate tx) {
    this.jdbc = jdbc;
    this.tx = tx;
  }

  @Override
  public void run(DomainEventHandler handler, DomainEvent event) throws Exception {
    if (event.id() == null) {
      handler.handle(event);
      return;
    }
    String handlerName = handler.getClass().getName();
    try {
      tx.executeWithoutResult(status -> {
        int inserted = jdbc.update(
            "INSERT INTO processed_event (event_id, handler) VALUES (?::uuid, ?) ON CONFLICT DO NOTHING",
            event.id(), handlerName);
        if (inserted == 0) return; // đã xử lý trước đó
        try {
          handler.handle(event);
        } catch (RuntimeException e) {
          throw e;
        } catch (Exception e) {
          throw new HandlerFailure(e);
        }
      });
    } catch (HandlerFailure e) {
      throw (Exception) e.getCause();
    }
  }

  private static final class HandlerFailure extends RuntimeException {
    HandlerFailure(Exception cause) {
      super(cause);
    }
  }
}
