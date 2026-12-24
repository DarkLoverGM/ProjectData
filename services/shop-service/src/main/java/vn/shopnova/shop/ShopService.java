package vn.shopnova.shop;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;
import vn.shopnova.shop.client.AuthClient;
import vn.shopnova.shop.common.Patch;
import vn.shopnova.shop.common.Slugs;

@Service
public class ShopService {

  public static final String SHOP_APPROVED_EVENT = "shop.approved";
  public static final String SHOP_CHANGED_EVENT = "shop.changed";

  private final ShopRepository shops;
  private final AuthClient auth;
  private final OutboxEventPublisher outbox;

  public ShopService(ShopRepository shops, AuthClient auth, OutboxEventPublisher outbox) {
    this.shops = shops;
    this.auth = auth;
    this.outbox = outbox;
  }

  /** Danh sách gian hàng (kèm owner; {@code all=true} thì kèm cả email). */
  @Transactional(readOnly = true)
  public List<Shop> findAll(boolean onlyApproved) {
    Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");
    List<Shop> items = onlyApproved ? shops.findByStatus(Shop.APPROVED, sort) : shops.findAll(sort);
    Map<UUID, Map<String, Object>> users = auth.usersByIds(items.stream().map(s -> s.ownerId).toList());
    for (Shop s : items) {
      s.with("owner", AuthClient.toPublicUser(users.get(s.ownerId), !onlyApproved));
    }
    return items;
  }

  /** Gian hàng của tôi (null nếu chưa đăng ký) kèm owner đầy đủ. */
  @Transactional(readOnly = true)
  public Shop findByOwner(UUID ownerId) {
    return shops.findByOwnerId(ownerId).map(this::withFullOwner).orElse(null);
  }

  @Transactional(readOnly = true)
  public Shop findOne(String idOrSlug) {
    Shop shop =
        (Slugs.isUuid(idOrSlug) ? shops.findById(UUID.fromString(idOrSlug)) : shops.findBySlug(idOrSlug))
            .orElseThrow(() -> ApiException.notFound("Không tìm thấy gian hàng"));
    Map<String, Object> owner = auth.usersByIds(List.of(shop.ownerId)).get(shop.ownerId);
    shop.with("owner", AuthClient.toPublicUser(owner, false));
    return shop;
  }

  private Shop withFullOwner(Shop shop) {
    Map<String, Object> owner = auth.usersByIds(List.of(shop.ownerId)).get(shop.ownerId);
    if (owner != null) {
      Map<String, Object> copy = new LinkedHashMap<>(owner);
      copy.remove("passwordHash");
      shop.with("owner", copy);
    } else {
      shop.with("owner", null);
    }
    return shop;
  }

  @Transactional
  public Shop register(UUID ownerId, ShopBodies.ShopBody dto) {
    if (shops.findByOwnerId(ownerId).isPresent()) {
      throw ApiException.conflict("Tài khoản của bạn đã đăng ký gian hàng rồi");
    }
    String baseSlug = Slugs.slugify(dto.name);
    if (baseSlug.isEmpty()) baseSlug = "shop";
    String slug = shops.existsBySlug(baseSlug) ? baseSlug + "-" + Slugs.base36Now() : baseSlug;

    Shop shop = new Shop();
    shop.ownerId = ownerId;
    shop.name = dto.name.strip();
    shop.slug = slug;
    String description = Patch.value(dto.description);
    shop.description = description == null ? null : description.strip();
    shop.logoUrl = Patch.value(dto.logoUrl);
    shop.businessLicenseUrl = Patch.value(dto.businessLicenseUrl);
    shop.status = Shop.PENDING;
    shops.saveAndFlush(shop);
    publishChanged(shop.id);
    return shop;
  }

  @Transactional
  public Shop updateMine(UUID ownerId, ShopBodies.ShopBody dto) {
    Shop shop = shops.findByOwnerId(ownerId).orElseThrow(() -> ApiException.notFound("Bạn chưa đăng ký gian hàng"));
    if (dto.name != null) shop.name = dto.name.strip();
    if (Patch.present(dto.description)) {
      String d = Patch.value(dto.description);
      shop.description = d == null ? null : d.strip();
    }
    if (Patch.present(dto.logoUrl)) shop.logoUrl = Patch.value(dto.logoUrl);
    if (Patch.present(dto.businessLicenseUrl)) shop.businessLicenseUrl = Patch.value(dto.businessLicenseUrl);
    shops.saveAndFlush(shop);
    publishChanged(shop.id);
    return shop;
  }

  /**
   * Duyệt / đình chỉ gian hàng, cộng điểm phạt (>= 10 tự đình chỉ). Kết quả approved → phát
   * {@code shop.approved} để auth-service nâng role chủ shop customer → seller.
   */
  @Transactional
  public Shop review(UUID shopId, ShopBodies.ReviewShopBody dto) {
    Shop shop = shops.findById(shopId).orElseThrow(() -> ApiException.notFound("Không tìm thấy gian hàng"));
    int penaltyPoints = shop.penaltyPoints + (dto.addPenaltyPoints() == null ? 0 : dto.addPenaltyPoints());
    String nextStatus = nextStatus(penaltyPoints, dto.status());
    shop.penaltyPoints = penaltyPoints;
    shop.status = nextStatus;
    shops.saveAndFlush(shop);

    if (Shop.APPROVED.equals(nextStatus)) {
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("shopId", shop.id.toString());
      payload.put("ownerId", shop.ownerId.toString());
      outbox.publish(SHOP_APPROVED_EVENT, payload);
    }
    publishChanged(shop.id);
    return withFullOwner(shop);
  }

  /** Điểm phạt từ 10 trở lên thì luôn đình chỉ, bất kể trạng thái Admin chọn. */
  static String nextStatus(int penaltyPoints, String requested) {
    return penaltyPoints >= 10 ? Shop.SUSPENDED : requested;
  }

  /** Báo cho product / campaign / coupon xóa cache shop. Gọi trong transaction. */
  public void publishChanged(UUID shopId) {
    outbox.publish(SHOP_CHANGED_EVENT, Map.of("shopId", shopId.toString()));
  }
}
