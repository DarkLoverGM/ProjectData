package vn.shopnova.customer.customer;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.customer.client.RemoteClients;
import vn.shopnova.customer.customer.dto.CustomerRequests;

@Service
public class CustomerService {

  private static final Logger log = LoggerFactory.getLogger(CustomerService.class);

  private final CustomerRepository customers;
  private final RemoteClients remote;
  private final TransactionTemplate tx;

  public CustomerService(CustomerRepository customers, RemoteClients remote, TransactionTemplate tx) {
    this.customers = customers;
    this.remote = remote;
    this.tx = tx;
  }

  // ---------------------------------------------------------------- hồ sơ

  /**
   * Hồ sơ của user; chưa có (vd sự kiện {@code user.registered} chưa tới) thì tạo ngay, lấy
   * displayName/email từ auth-service. User không tồn tại → 404; auth-service lỗi → 503.
   */
  public Customer getOrCreateForUser(UUID userId) {
    return customers.findByUserId(userId).orElseGet(() -> createForUser(userId));
  }

  private Customer createForUser(UUID userId) {
    Map<String, Object> user = remote.user(userId);
    return createIfAbsent(userId, str(user.get("displayName")), str(user.get("email")));
  }

  /** Idempotent: dùng chung cho API by-user và sự kiện user.registered. */
  public Customer createIfAbsent(UUID userId, String displayName, String email) {
    String fullName = displayName == null || displayName.isBlank() ? "Khách hàng" : displayName;
    if (fullName.length() > 120) fullName = fullName.substring(0, 120);
    if (email != null && email.length() > 255) email = email.substring(0, 255);
    final String name = fullName;
    final String mail = email;
    return tx.execute(
        s -> {
          customers.insertIfAbsent(userId, name, mail);
          return customers.findByUserId(userId).orElseThrow();
        });
  }

  public Map<String, Object> updateMe(UUID userId, CustomerRequests.UpdateCustomer dto) {
    Customer existing = getOrCreateForUser(userId);
    Customer saved =
        tx.execute(
            s -> {
              Customer c = customers.findById(existing.getId()).orElseThrow();
              apply(c, dto);
              return customers.saveAndFlush(c);
            });
    return CustomerViews.full(saved);
  }

  /** Kèm relation {@code user} — 1 lời gọi batch tới auth-service cho cả trang. */
  public Paginated<Map<String, Object>> findAll(PageQuery query) {
    Page<Customer> page = customers.findAllBy(query.pageable(Sort.by(Sort.Direction.DESC, "createdAt")));
    List<UUID> userIds =
        page.getContent().stream().map(Customer::getUserId).filter(Objects::nonNull).distinct().toList();
    Map<String, Map<String, Object>> byId = new HashMap<>();
    try {
      for (Map<String, Object> u : remote.users(userIds)) byId.put(str(u.get("id")), u);
    } catch (RuntimeException e) {
      log.warn("Không lấy được user cho danh sách customer: {}", e.getMessage());
    }
    return Paginated.of(
        page.getContent().stream()
            .map(c -> withUser(c, c.getUserId() == null ? null : byId.get(c.getUserId().toString())))
            .toList(),
        page.getTotalElements(),
        query);
  }

  /** Kèm relation {@code user} (auth-service) và {@code orders} (order-service); lỗi → null. */
  public Map<String, Object> findOne(UUID id) {
    Customer c = customers.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy khách hàng"));
    Map<String, Object> user = null;
    if (c.getUserId() != null) {
      try {
        user = remote.user(c.getUserId());
      } catch (RuntimeException e) {
        log.warn("Không lấy được user {}: {}", c.getUserId(), e.getMessage());
      }
    }
    Map<String, Object> m = withUser(c, user);
    List<Object> orders = null;
    try {
      orders = remote.ordersByCustomer(c.getId());
    } catch (RuntimeException e) {
      log.warn("Không lấy được đơn hàng của customer {}: {}", c.getId(), e.getMessage());
    }
    m.put("orders", orders);
    return m;
  }

  public Map<String, Object> create(CustomerRequests.CreateCustomer dto) {
    Customer c = new Customer();
    apply(c, dto.asUpdate());
    return CustomerViews.full(customers.saveAndFlush(c));
  }

  public Map<String, Object> update(UUID id, CustomerRequests.UpdateCustomer dto) {
    tx.executeWithoutResult(
        s -> {
          Customer c =
              customers.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy khách hàng"));
          apply(c, dto);
          customers.saveAndFlush(c);
        });
    return findOne(id);
  }

  private static Map<String, Object> withUser(Customer c, Map<String, Object> user) {
    Map<String, Object> m = CustomerViews.full(c);
    m.put("user", user);
    return m;
  }

  private static String str(Object o) {
    return o == null ? null : o.toString();
  }

  static void apply(Customer c, CustomerRequests.UpdateCustomer dto) {
    if (dto.fullName() != null) c.setFullName(dto.fullName());
    if (dto.phone() != null) c.setPhone(dto.phone());
    if (dto.email() != null) c.setEmail(dto.email());
    if (dto.address() != null) c.setAddress(dto.address());
    if (dto.city() != null) c.setCity(dto.city());
    if (dto.district() != null) c.setDistrict(dto.district());
    if (dto.ward() != null) c.setWard(dto.ward());
    if (dto.gender() != null) c.setGender(dto.gender());
    if (dto.dateOfBirth() != null) {
      try {
        c.setDateOfBirth(LocalDate.parse(dto.dateOfBirth().substring(0, 10)));
      } catch (DateTimeParseException | IndexOutOfBoundsException e) {
        throw ApiException.badRequest("dateOfBirth must be a valid ISO 8601 date string");
      }
    }
  }
}
