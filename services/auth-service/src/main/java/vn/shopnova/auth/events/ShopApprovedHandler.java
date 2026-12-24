package vn.shopnova.auth.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.messaging.DomainEvent;
import vn.shopnova.common.messaging.DomainEventHandler;
import vn.shopnova.auth.user.UserRepository;

/** {@code shop.approved}: chủ shop đang là customer được nâng lên seller (idempotent). */
@Component
public class ShopApprovedHandler implements DomainEventHandler {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Payload(String shopId, String ownerId) {}

  private final UserRepository users;
  private final ObjectMapper mapper;

  public ShopApprovedHandler(UserRepository users, ObjectMapper mapper) {
    this.users = users;
    this.mapper = mapper;
  }

  @Override
  public Set<String> eventTypes() {
    return Set.of("shop.approved");
  }

  @Override
  public void handle(DomainEvent event) {
    Payload p = event.payloadAs(mapper, Payload.class);
    if (p.ownerId() == null) return;
    users
        .findById(UUID.fromString(p.ownerId()))
        .filter(u -> Roles.CUSTOMER.equals(u.getRole()))
        .ifPresent(
            u -> {
              u.setRole(Roles.SELLER);
              users.save(u);
            });
  }
}
