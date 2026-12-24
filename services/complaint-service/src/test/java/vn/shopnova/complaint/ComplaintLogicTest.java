package vn.shopnova.complaint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.complaint.common.UserViews;
import vn.shopnova.complaint.ComplaintDtos.CreateComplaintRequest;
import vn.shopnova.complaint.ComplaintDtos.ReplyComplaintRequest;

class ComplaintLogicTest {

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void locTrangThaiGiongIsEnum() {
    assertNull(ComplaintController.checkStatus(null));
    assertEquals("open", ComplaintController.checkStatus("open"));
    assertEquals("in_progress", ComplaintController.checkStatus("in_progress"));
    ApiException e = assertThrows(ApiException.class, () -> ComplaintController.checkStatus("closed"));
    assertEquals(
        List.of("status must be one of the following values: open, in_progress, resolved, rejected"),
        e.body().get("message"));
    assertThrows(ApiException.class, () -> ComplaintController.checkStatus(""));
  }

  @Test
  void validateTaoKhieuNai() {
    assertTrue(validator.validate(new CreateComplaintRequest(null, "Hàng lỗi", "Sản phẩm bị vỡ", null)).isEmpty());
    assertFalse(validator.validate(new CreateComplaintRequest(null, "ab", "Sản phẩm bị vỡ", null)).isEmpty());
    assertFalse(validator.validate(new CreateComplaintRequest(null, "Hàng lỗi", "vỡ", null)).isEmpty());
    assertFalse(validator.validate(new CreateComplaintRequest(null, null, "Sản phẩm bị vỡ", null)).isEmpty());
    List<String> six = List.of("http://a.vn/1", "http://a.vn/2", "http://a.vn/3", "http://a.vn/4", "http://a.vn/5", "http://a.vn/6");
    assertFalse(validator.validate(new CreateComplaintRequest(null, "Hàng lỗi", "Sản phẩm bị vỡ", six)).isEmpty());
  }

  @Test
  void urlBangChungGiongIsUrlRequireTldFalse() {
    for (String ok : List.of(
        "http://localhost:3000/uploads/1-abc.png",
        "https://cdn.example.com/a/b.jpg?x=1",
        "example.com/a.png",
        "localhost/a.png",
        "http://127.0.0.1:8085/uploads/x.webp")) {
      assertTrue(
          validator.validate(new CreateComplaintRequest(null, "Hàng lỗi", "Sản phẩm bị vỡ", List.of(ok))).isEmpty(), ok);
    }
    for (String bad : List.of("javascript:alert(1)", "not a url", "", "http://", "data:image/png;base64,AAAA")) {
      assertFalse(
          validator.validate(new CreateComplaintRequest(null, "Hàng lỗi", "Sản phẩm bị vỡ", List.of(bad))).isEmpty(), bad);
    }
  }

  @Test
  void validateTraLoi() {
    assertTrue(validator.validate(new ReplyComplaintRequest("", null)).isEmpty());
    assertTrue(validator.validate(new ReplyComplaintRequest("Đã xử lý", "rejected")).isEmpty());
    assertFalse(validator.validate(new ReplyComplaintRequest("Đã xử lý", "done")).isEmpty());
    assertFalse(validator.validate(new ReplyComplaintRequest(null, null)).isEmpty());
    assertFalse(validator.validate(new ReplyComplaintRequest("x".repeat(5001), null)).isEmpty());
  }

  @Test
  void hinhDangUserVaOrderGiongNestJs() {
    JsonNode user = json.readTree(
        "{\"id\":\"u1\",\"email\":\"a@b.c\",\"username\":\"a\",\"displayName\":\"A\",\"role\":\"customer\","
            + "\"provider\":\"local\",\"firebaseUid\":\"f\",\"avatarUrl\":null,\"isActive\":true}");
    JsonNode priv = UserViews.publicUser(user, true);
    assertEquals("a@b.c", priv.get("email").asString());
    assertFalse(priv.has("firebaseUid"));
    JsonNode pub = UserViews.publicUser(user, false);
    assertFalse(pub.has("email"));
    assertFalse(pub.has("firebaseUid"));

    JsonNode order = json.readTree(
        "{\"id\":\"o1\",\"orderCode\":\"OD1\",\"totalAmount\":10.5,\"orderDetails\":[{}],\"customer\":{\"id\":\"c\"},\"note\":null}");
    JsonNode cols = UserViews.orderColumns(order);
    assertEquals("OD1", cols.get("orderCode").asString());
    assertTrue(cols.has("note"));
    assertFalse(cols.has("orderDetails"));
    assertFalse(cols.has("customer"));
  }

  @Test
  void docMemKhiServiceKhacLoi() {
    assertTrue(
        vn.shopnova.complaint.client.Lookups.soft(
                "x", () -> { throw ApiException.serviceUnavailable("down"); })
            .isEmpty());
    assertEquals(
        java.util.Map.of("a", 1), vn.shopnova.complaint.client.Lookups.soft("x", () -> java.util.Map.of("a", 1)));
  }

  @Test
  void goiSongSongBoQuaKetQuaNull() {
    java.util.UUID a = java.util.UUID.randomUUID();
    java.util.UUID b = java.util.UUID.randomUUID();
    var out = vn.shopnova.complaint.client.Lookups.parallel(
        java.util.Arrays.asList(a, b, a, null), id -> id.equals(a) ? "A" : null);
    assertEquals(java.util.Map.of(a, "A"), out);
  }

  @Test
  void thongBaoLoiKemTenFieldGiongClassValidator() {
    java.util.Set<String> msgs = new java.util.TreeSet<>();
    validator
        .validate(new CreateComplaintRequest(null, "ab", "x".repeat(5001), List.of("javascript:alert(1)")))
        .forEach(v -> msgs.add(v.getMessage()));
    assertEquals(
        new java.util.TreeSet<>(List.of(
            "subject must be longer than or equal to 3 characters",
            "content must be shorter than or equal to 5000 characters",
            "each value in evidenceUrls must be a URL address")),
        msgs);
  }
}
