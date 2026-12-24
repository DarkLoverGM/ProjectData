package vn.shopnova.customer.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.customer.customer.Customer;
import vn.shopnova.customer.customer.CustomerRepository;

/**
 * {@code order.placed}: bổ sung SĐT/địa chỉ cho customer nếu còn trống và cộng điểm thưởng.
 * (Xóa giỏ hàng do cart-service tự làm khi nghe cùng sự kiện.) Consumer chạy handler trong
 * transaction kèm bản ghi processed_event nên không cộng điểm hai lần.
 */
@Component
public class OrderPlacedHandler implements DomainEventHandler {

  private static final Logger log = LoggerFactory.getLogger(OrderPlacedHandler.class);

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Payload(
      String userId, String customerId, Integer earnedPoints, String shippingPhone, String shippingAddress) {}

  private final CustomerRepository customers;
  private final ObjectMapper mapper;

  public OrderPlacedHandler(CustomerRepository customers, ObjectMapper mapper) {
    this.customers = customers;
    this.mapper = mapper;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of("order.placed");
  }

  @Override
  public void handle(DomainEvent event) {
    Payload p = event.payloadAs(mapper, Payload.class);
    Optional<Customer> found = Optional.empty();
    if (p.customerId() != null) found = customers.findByIdForUpdate(UUID.fromString(p.customerId()));
    if (found.isEmpty() && p.userId() != null) {
      found = customers.findByUserId(UUID.fromString(p.userId()))
          .flatMap(c -> customers.findByIdForUpdate(c.getId()));
    }
    if (found.isEmpty()) {
      log.warn("order.placed {}: không tìm thấy customer {}", event.id(), p.customerId());
      return;
    }
    Customer c = found.get();
    apply(c, p);
    customers.save(c);
  }

  static void apply(Customer c, Payload p) {
    if (c.getPhone() == null && p.shippingPhone() != null && !p.shippingPhone().isBlank()) {
      c.setPhone(p.shippingPhone().trim());
    }
    if (c.getAddress() == null && p.shippingAddress() != null && !p.shippingAddress().isBlank()) {
      c.setAddress(p.shippingAddress().trim());
    }
    c.setLoyaltyPoints(c.getLoyaltyPoints() + (p.earnedPoints() == null ? 0 : p.earnedPoints()));
  }
}
