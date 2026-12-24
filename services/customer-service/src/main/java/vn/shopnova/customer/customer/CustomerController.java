package vn.shopnova.customer.customer;

import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.AuthUser;
import vn.shopnova.common.auth.CurrentUser;
import vn.shopnova.common.auth.Roles;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.customer.customer.dto.CustomerRequests;

/** Hồ sơ khách hàng. Giỏ hàng ({@code /api/customers/me/cart/**}) do cart-service phục vụ. */
@RestController
@RequestMapping("/api/customers")
public class CustomerController {

  private final CustomerService customers;

  public CustomerController(CustomerService customers) {
    this.customers = customers;
  }

  private static UUID uid(AuthUser user) {
    return UUID.fromString(user.id());
  }

  @GetMapping("/me")
  public Map<String, Object> me(@CurrentUser AuthUser user) {
    return CustomerViews.full(customers.getOrCreateForUser(uid(user)));
  }

  @PatchMapping("/me")
  public Map<String, Object> updateMe(
      @CurrentUser AuthUser user, @Valid @RequestBody CustomerRequests.UpdateCustomer dto) {
    return customers.updateMe(uid(user), dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping
  public Paginated<Map<String, Object>> findAll(
      @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer limit) {
    return customers.findAll(PageQuery.of(page, limit));
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @GetMapping("/{id}")
  public Map<String, Object> findOne(@PathVariable UUID id) {
    return customers.findOne(id);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@Valid @RequestBody CustomerRequests.CreateCustomer dto) {
    return customers.create(dto);
  }

  @Roles({Roles.ADMIN, Roles.STAFF})
  @PatchMapping("/{id}")
  public Map<String, Object> update(
      @PathVariable UUID id, @Valid @RequestBody CustomerRequests.UpdateCustomer dto) {
    return customers.update(id, dto);
  }
}
