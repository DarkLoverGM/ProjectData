package vn.shopnova.campaign.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductClientTest {

  @Test
  void snapshotBecomesPublicProductShape() {
    UUID id = UUID.randomUUID();
    Map<String, Object> snap = new HashMap<>();
    snap.put("id", id.toString());
    snap.put("name", "Áo");
    snap.put("shopOwnerId", UUID.randomUUID().toString());
    snap.put("shopName", "Shop");
    snap.put("shopSlug", "shop");
    snap.put("shopStatus", "approved");
    Map<UUID, Map<String, Object>> map = ProductClient.byId(List.of(snap), true);
    assertThat(map.get(id)).containsOnlyKeys("id", "name");
  }

  @Test
  void softDeletedCategoryOrBrandIsTreatedAsMissing() {
    UUID live = UUID.randomUUID();
    UUID gone = UUID.randomUUID();
    Map<String, Object> a = new HashMap<>(Map.of("id", live.toString(), "name", "A"));
    a.put("deletedAt", null);
    Map<String, Object> b = Map.of("id", gone.toString(), "name", "B", "deletedAt", "2026-01-01T00:00:00Z");
    assertThat(ProductClient.byId(List.of(a, b), false)).containsOnlyKeys(live);
  }
}
