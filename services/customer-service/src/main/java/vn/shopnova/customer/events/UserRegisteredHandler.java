package vn.shopnova.customer.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.customer.customer.CustomerService;

/**
 * {@code user.registered} (auth-service): tạo hồ sơ khách hàng 1-1 nếu chưa có — thay cho việc
 * NestJS tạo customer trong cùng transaction với user. Idempotent (INSERT ... ON CONFLICT DO NOTHING).
 */
@Component
public class UserRegisteredHandler implements DomainEventHandler {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Payload(String userId, String email, String displayName) {}

  private final CustomerService customers;
  private final ObjectMapper mapper;

  public UserRegisteredHandler(CustomerService customers, ObjectMapper mapper) {
    this.customers = customers;
    this.mapper = mapper;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of("user.registered");
  }

  @Override
  public void handle(DomainEvent event) {
    Payload p = event.payloadAs(mapper, Payload.class);
    if (p.userId() == null) return;
    customers.createIfAbsent(UUID.fromString(p.userId()), p.displayName(), p.email());
  }
}
