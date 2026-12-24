package vn.shopnova.auth.user;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.web.PageQuery;
import vn.shopnova.common.web.Paginated;
import vn.shopnova.auth.customer.CustomerClient;
import vn.shopnova.auth.user.dto.AdminUpdateUserRequest;
import vn.shopnova.auth.user.dto.UpdateProfileRequest;

@Service
public class UserService {

  private final UserRepository users;
  private final CustomerClient customers;

  public UserService(UserRepository users, CustomerClient customers) {
    this.users = users;
    this.customers = customers;
  }

  public User findById(UUID id) {
    return users.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy người dùng"));
  }

  public Optional<User> findByEmail(String email) {
    return users.findByEmailIgnoreCase(email);
  }

  public Optional<User> findByUsername(String username) {
    return users.findByUsername(username.toLowerCase());
  }

  public String generateUniqueUsername(String seed) {
    String base = seed.toLowerCase().replaceAll("[^a-z0-9_.]", "");
    if (base.length() > 22) base = base.substring(0, 22);
    if (base.isEmpty()) base = "user";
    String candidate = base.length() >= 3 ? base : base + "123";
    int suffix = 1;
    while (findByUsername(candidate).isPresent()) {
      candidate = base + "_" + suffix++;
    }
    return candidate;
  }

  /**
   * {@code toPublicUser(findById(id), true)} — kèm relation customer, lấy từ customer-service
   * (gọi NGOÀI transaction DB).
   */
  public Map<String, Object> publicWithCustomer(User user) {
    return UserViews.publicUser(user, true, customers.byUser(user.getId()));
  }

  public Map<String, Object> getMe(UUID userId) {
    return publicWithCustomer(findById(userId));
  }

  public Map<String, Object> updateProfile(UUID userId, UpdateProfileRequest dto) {
    User user = findById(userId);
    String username = checkUsername(dto.username(), userId);
    if (dto.displayName() != null) user.setDisplayName(dto.displayName());
    if (username != null) user.setUsername(username);
    if (dto.avatarUrl() != null) user.setAvatarUrl(dto.avatarUrl());
    user = users.saveAndFlush(user);
    return publicWithCustomer(user);
  }

  public Paginated<Map<String, Object>> listAll(PageQuery query) {
    Page<User> page =
        users.findAllBy(query.pageable(Sort.by(Sort.Direction.DESC, "createdAt")));
    List<User> items = page.getContent();
    // 1 lời gọi batch cho cả trang (tránh N+1)
    Map<String, Map<String, Object>> byUser =
        customers.byUsers(items.stream().map(User::getId).toList());
    return Paginated.of(
        items.stream()
            .map(u -> UserViews.publicUser(u, true, byUser.get(u.getId().toString())))
            .toList(),
        page.getTotalElements(),
        query);
  }

  public Map<String, Object> adminUpdate(UUID id, AdminUpdateUserRequest dto) {
    User user = findById(id);
    String username = checkUsername(dto.username(), id);
    if (dto.displayName() != null) user.setDisplayName(dto.displayName());
    if (username != null) user.setUsername(username);
    if (dto.avatarUrl() != null) user.setAvatarUrl(dto.avatarUrl());
    if (dto.role() != null) user.setRole(dto.role());
    if (dto.isActive() != null) user.setActive(dto.isActive());
    user = users.saveAndFlush(user);
    return publicWithCustomer(user);
  }

  private String checkUsername(String raw, UUID selfId) {
    if (raw == null || raw.isEmpty()) return null;
    String username = raw.toLowerCase();
    Optional<User> existing = users.findByUsername(username);
    if (existing.isPresent() && !existing.get().getId().equals(selfId)) {
      throw ApiException.conflict("Username đã được sử dụng");
    }
    return username;
  }
}
