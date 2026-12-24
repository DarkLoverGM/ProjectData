package vn.shopnova.cart.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.cart.cart.CartService;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;

/** {@code order.placed}: xóa giỏ hàng của người mua, phát realtime {@code cart:updated []} sau commit. */
@Component
public class OrderPlacedHandler implements DomainEventHandler {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Payload(String userId) {}

  private final CartService cart;
  private final ObjectMapper mapper;

  public OrderPlacedHandler(CartService cart, ObjectMapper mapper) {
    this.cart = cart;
    this.mapper = mapper;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of("order.placed");
  }

  @Override
  public void handle(DomainEvent event) {
    Payload p = event.payloadAs(mapper, Payload.class);
    if (p.userId() == null) return;
    cart.clearAfterOrder(UUID.fromString(p.userId()));
  }
}
