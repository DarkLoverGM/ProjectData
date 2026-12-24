package vn.shopnova.shop;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.error.ApiException;

/** API nội bộ (CONTRACTS.md §3, chỉ gọi được với header X-Internal-Token). Trả ShopDto = Shop không kèm owner. */
@RestController
@RequestMapping("/internal/shops")
public class InternalShopController {

  private final ShopRepository shops;

  public InternalShopController(ShopRepository shops) {
    this.shops = shops;
  }

  public record IdsBody(@NotNull @Size(max = 1000) List<UUID> ids) {}

  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public Shop byId(@PathVariable UUID id) {
    return shops.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy gian hàng"));
  }

  @GetMapping("/by-owner/{ownerId}")
  @Transactional(readOnly = true)
  public Shop byOwner(@PathVariable UUID ownerId) {
    return shops.findByOwnerId(ownerId).orElseThrow(() -> ApiException.notFound("Không tìm thấy gian hàng"));
  }

  @PostMapping("/batch")
  @Transactional(readOnly = true)
  public List<Shop> batch(@Valid @RequestBody IdsBody body) {
    List<UUID> ids = body.ids().stream().filter(Objects::nonNull).distinct().toList();
    return ids.isEmpty() ? List.of() : shops.findByIdIn(ids);
  }
}
