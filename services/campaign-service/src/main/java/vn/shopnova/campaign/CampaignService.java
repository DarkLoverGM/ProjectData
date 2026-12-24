package vn.shopnova.campaign;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.shopnova.campaign.client.ProductClient;
import vn.shopnova.campaign.client.ShopClient;
import vn.shopnova.campaign.client.ShopDto;
import vn.shopnova.campaign.common.Errors;
import vn.shopnova.campaign.common.Slugs;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.messaging.OutboxEventPublisher;

@Service
public class CampaignService {

  public static final String REGISTRATION_APPROVED_EVENT = "campaign.registration-approved";

  private final CampaignRepository campaigns;
  private final CampaignProductRepository campaignProducts;
  private final ProductClient products;
  private final ShopClient shops;
  private final OutboxEventPublisher outbox;

  public CampaignService(
      CampaignRepository campaigns,
      CampaignProductRepository campaignProducts,
      ProductClient products,
      ShopClient shops,
      OutboxEventPublisher outbox) {
    this.campaigns = campaigns;
    this.campaignProducts = campaignProducts;
    this.products = products;
    this.shops = shops;
    this.outbox = outbox;
  }

  /** Mọi sự kiện kèm campaignProducts { product, shop }. */
  @Transactional(readOnly = true)
  public List<Campaign> findAll() {
    List<Campaign> list = campaigns.findByDeletedAtIsNull(Sort.by(Sort.Direction.DESC, "createdAt"));
    attachRegistrations(list, false);
    return list;
  }

  /** Sự kiện đang diễn ra, chỉ kèm đăng ký đã duyệt; product kèm brand, category, shop. */
  @Transactional(readOnly = true)
  public List<Campaign> findActive() {
    Instant now = Instant.now();
    List<Campaign> list =
        campaigns.findByIsActiveTrueAndDeletedAtIsNull(Sort.by(Sort.Direction.DESC, "startDate")).stream()
            .filter(c -> isRunning(c, now))
            .toList();
    attachRegistrations(list, true);
    return list;
  }

  static boolean isRunning(Campaign c, Instant now) {
    return !c.startDate.isAfter(now) && !c.endDate.isBefore(now);
  }

  private void attachRegistrations(List<Campaign> list, boolean activeOnly) {
    if (list.isEmpty()) return;
    Map<UUID, List<CampaignProduct>> byCampaign =
        campaignProducts.findByCampaignIdIn(list.stream().map(c -> c.id).toList()).stream()
            .filter(cp -> !activeOnly || CampaignProduct.APPROVED.equals(cp.status))
            .sorted(Comparator.comparing((CampaignProduct cp) -> cp.createdAt))
            .collect(Collectors.groupingBy(cp -> cp.campaignId));
    List<CampaignProduct> all = byCampaign.values().stream().flatMap(Collection::stream).toList();
    attachProductAndShop(all, activeOnly);
    for (Campaign c : list) {
      c.with("campaignProducts", byCampaign.getOrDefault(c.id, List.of()));
    }
  }

  /**
   * Gắn {@code product} (product-service lookup, 1 lời gọi) và {@code shop} (cache shopSummary / 1 lời gọi
   * batch). {@code productDetails} = thêm {@code product.brand/category/shop} (mỗi loại 1 lời gọi batch).
   */
  private void attachProductAndShop(Collection<CampaignProduct> regs, boolean productDetails) {
    if (regs.isEmpty()) return;
    Map<UUID, Map<String, Object>> productMap = products.lookup(regs.stream().map(cp -> cp.productId).toList());
    List<UUID> shopIds = new java.util.ArrayList<>(regs.stream().map(cp -> cp.shopId).filter(Objects::nonNull).toList());
    if (productDetails) {
      productMap.values().forEach(p -> {
        UUID sid = uuid(p.get("shopId"));
        if (sid != null) shopIds.add(sid);
      });
    }
    Map<UUID, ShopDto> shopMap = shops.byIds(shopIds);
    if (productDetails && !productMap.isEmpty()) {
      Map<UUID, Map<String, Object>> cats =
          products.categories(productMap.values().stream().map(p -> uuid(p.get("categoryId"))).toList());
      Map<UUID, Map<String, Object>> brands =
          products.brands(productMap.values().stream().map(p -> uuid(p.get("brandId"))).toList());
      for (Map<String, Object> p : productMap.values()) {
        UUID cid = uuid(p.get("categoryId"));
        UUID bid = uuid(p.get("brandId"));
        UUID sid = uuid(p.get("shopId"));
        p.put("brand", bid == null ? null : brands.get(bid));
        p.put("category", cid == null ? null : cats.get(cid));
        p.put("shop", sid == null ? null : shopMap.get(sid));
      }
    }
    for (CampaignProduct cp : regs) {
      cp.with("product", productMap.get(cp.productId));
      cp.with("shop", cp.shopId == null ? null : shopMap.get(cp.shopId));
    }
  }

  private static UUID uuid(Object o) {
    return o == null ? null : UUID.fromString(o.toString());
  }

  @Transactional
  public Campaign create(CampaignBodies.CreateCampaignBody dto) {
    Instant start = parseDate(dto.startDate(), "startDate");
    Instant end = parseDate(dto.endDate(), "endDate");
    String baseSlug = Slugs.slugify(dto.name());
    if (baseSlug.isEmpty()) baseSlug = "campaign";
    String slug = campaigns.existsBySlug(baseSlug) ? baseSlug + "-" + Slugs.base36Now() : baseSlug;

    Campaign c = new Campaign();
    c.name = dto.name();
    c.slug = slug;
    c.bannerUrl = dto.bannerUrl();
    c.description = dto.description();
    c.startDate = start;
    c.endDate = end;
    if (dto.minDiscountPercent() != null) c.minDiscountPercent = dto.minDiscountPercent();
    if (dto.maxSlots() != null) c.maxSlots = dto.maxSlots();
    if (dto.isActive() != null) c.isActive = dto.isActive();
    return campaigns.saveAndFlush(c);
  }

  /** Chi tiết một sự kiện (chưa xóa mềm) kèm campaignProducts { product, shop }. */
  @Transactional(readOnly = true)
  public Campaign findOne(UUID id) {
    Campaign c = campaigns.findByIdAndDeletedAtIsNull(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy sự kiện"));
    attachRegistrations(List.of(c), false);
    return c;
  }

  /** Cập nhật từng phần; ngày kết thúc phải sau ngày bắt đầu (tính trên giá trị sau khi gộp). */
  @Transactional
  public Campaign update(UUID id, CampaignBodies.UpdateCampaignBody dto) {
    Campaign c = campaigns.findByIdAndDeletedAtIsNull(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy sự kiện"));
    Instant start = dto.startDate() != null ? parseDate(dto.startDate(), "startDate") : c.startDate;
    Instant end = dto.endDate() != null ? parseDate(dto.endDate(), "endDate") : c.endDate;
    validateWindow(start, end);
    if (dto.name() != null) c.name = dto.name();
    if (dto.bannerUrl() != null) c.bannerUrl = dto.bannerUrl();
    if (dto.description() != null) c.description = dto.description();
    c.startDate = start;
    c.endDate = end;
    if (dto.minDiscountPercent() != null) c.minDiscountPercent = dto.minDiscountPercent();
    if (dto.maxSlots() != null) c.maxSlots = dto.maxSlots();
    if (dto.isActive() != null) c.isActive = dto.isActive();
    return campaigns.saveAndFlush(c);
  }

  static void validateWindow(Instant start, Instant end) {
    if (end.isBefore(start)) {
      throw Errors.validation("endDate must not be before startDate");
    }
  }

  /** Như {@code @IsDateString()} + {@code new Date(str)}: ngày, ngày-giờ (có/không múi giờ). */
  static Instant parseDate(String s, String field) {
    try {
      return OffsetDateTime.parse(s).toInstant();
    } catch (DateTimeParseException ignored) {
      // thử định dạng khác
    }
    try {
      return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC);
    } catch (DateTimeParseException ignored) {
      // thử định dạng khác
    }
    try {
      return LocalDate.parse(s).atStartOfDay().toInstant(ZoneOffset.UTC);
    } catch (DateTimeParseException e) {
      throw Errors.validation(field + " must be a valid ISO 8601 date string");
    }
  }

  @Transactional
  public Map<String, Object> remove(UUID id) {
    Campaign c = campaigns.findByIdAndDeletedAtIsNull(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy sự kiện"));
    c.deletedAt = Instant.now();
    campaigns.save(c);
    return Map.of("success", true);
  }

  @Transactional(readOnly = true)
  public List<Campaign> findTrash() {
    return campaigns.findByDeletedAtIsNotNullOrderByDeletedAtDesc();
  }

  private Campaign findDeleted(UUID id) {
    return campaigns.findByIdAndDeletedAtIsNotNull(id)
        .orElseThrow(() -> ApiException.notFound("Không tìm thấy sự kiện trong thùng rác"));
  }

  @Transactional
  public Campaign restore(UUID id) {
    Campaign c = findDeleted(id);
    c.deletedAt = null;
    return campaigns.saveAndFlush(c);
  }

  /** Xóa vĩnh viễn; khóa ngoại nội bộ campaign_db xóa luôn các đăng ký (ON DELETE CASCADE). */
  @Transactional
  public Map<String, Object> forceRemove(UUID id) {
    campaigns.delete(findDeleted(id));
    return Map.of("success", true);
  }

  /**
   * Shop đăng ký sản phẩm của mình vào sự kiện của Sàn. Gian hàng lấy từ shop-service (by-owner), sản phẩm
   * từ product-service; service đó lỗi → 503 (không đăng ký mù).
   */
  @Transactional
  public CampaignProduct registerProduct(
      UUID userId, UUID campaignId, CampaignBodies.RegisterCampaignProductBody dto) {
    Campaign campaign = campaigns.findByIdAndDeletedAtIsNull(campaignId).orElse(null);
    if (campaign == null || !campaign.isActive) {
      throw ApiException.notFound("Sự kiện không tồn tại hoặc đã kết thúc");
    }
    ShopDto shop = shops.byOwner(userId);
    if (shop == null || !ShopDto.APPROVED.equals(shop.status())) {
      throw ApiException.forbidden("Gian hàng của bạn phải được duyệt mới có thể tham gia sự kiện");
    }
    Map<String, Object> product = products.get(UUID.fromString(dto.productId()));
    if (product == null || !shop.id().equals(uuid(product.get("shopId")))) {
      throw ApiException.forbidden("Bạn chỉ có thể đăng ký sản phẩm thuộc gian hàng của mình");
    }
    UUID productId = uuid(product.get("id"));

    double maxAllowedPrice = maxAllowedPrice(new BigDecimal(String.valueOf(product.get("price"))), campaign.minDiscountPercent);
    if (dto.campaignPrice().doubleValue() > maxAllowedPrice) {
      throw ApiException.badRequest(
          "Giá sự kiện phải giảm tối thiểu " + campaign.minDiscountPercent + "% (tối đa "
              + formatVnd(Math.floor(maxAllowedPrice)) + "đ)");
    }
    long approvedCount = campaignProducts.countByCampaignIdAndStatus(campaignId, CampaignProduct.APPROVED);
    if (approvedCount >= campaign.maxSlots) {
      throw ApiException.badRequest("Sự kiện đã đủ số lượng slot tham gia");
    }
    if (campaignProducts.existsByCampaignIdAndProductId(campaignId, productId)) {
      throw ApiException.conflict("Sản phẩm này đã đăng ký vào sự kiện rồi");
    }
    CampaignProduct cp = new CampaignProduct();
    cp.campaignId = campaignId;
    cp.productId = productId;
    cp.shopId = shop.id();
    cp.campaignPrice = dto.campaignPrice();
    cp.status = CampaignProduct.PENDING;
    return campaignProducts.saveAndFlush(cp);
  }

  /** Giá tối đa được phép: price × (1 − minDiscountPercent / 100), như NestJS. */
  static double maxAllowedPrice(BigDecimal price, int minDiscountPercent) {
    return price.doubleValue() * (1 - minDiscountPercent / 100.0);
  }

  /** Như {@code toLocaleString('vi-VN')}: 1234567 → "1.234.567". */
  static String formatVnd(double value) {
    DecimalFormatSymbols symbols = new DecimalFormatSymbols();
    symbols.setGroupingSeparator('.');
    symbols.setDecimalSeparator(',');
    return new DecimalFormat("#,##0.###", symbols).format(value);
  }

  /**
   * Admin duyệt đăng ký. Duyệt → phát {@code campaign.registration-approved}; product-service đặt
   * {@code salePrice = campaignPrice}, {@code isFeatured = true} (bỏ qua nếu sản phẩm đã xóa mềm, như NestJS).
   */
  @Transactional
  public CampaignProduct reviewRegistration(UUID id, CampaignBodies.ReviewCampaignProductBody dto) {
    CampaignProduct reg = campaignProducts.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đăng ký sự kiện"));
    reg.status = dto.status();
    campaignProducts.saveAndFlush(reg);

    if (CampaignProduct.APPROVED.equals(dto.status())) {
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("registrationId", reg.id.toString());
      payload.put("productId", reg.productId.toString());
      payload.put("campaignPrice", reg.campaignPrice);
      outbox.publish(REGISTRATION_APPROVED_EVENT, payload);
    }
    attachProductAndShop(List.of(reg), false);
    if (CampaignProduct.APPROVED.equals(dto.status()) && reg.relation("product") instanceof Map<?, ?> p) {
      // product-service áp giá bất đồng bộ; response phản ánh luôn giá mới như NestJS
      @SuppressWarnings("unchecked")
      Map<String, Object> product = (Map<String, Object>) p;
      product.put("salePrice", reg.campaignPrice);
    }
    reg.with("campaign", campaigns.findByIdAndDeletedAtIsNull(reg.campaignId).orElse(null));
    return reg;
  }
}
