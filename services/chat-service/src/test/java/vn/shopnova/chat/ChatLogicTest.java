package vn.shopnova.chat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.chat.ChatDtos.SendMessageRequest;

class ChatLogicTest {

  @Test
  void limitTinNhanGiongNestJs() {
    assertEquals(60, ChatViews.clampLimit(null));
    assertEquals(60, ChatViews.clampLimit(""));
    assertEquals(60, ChatViews.clampLimit("abc"));
    assertEquals(1, ChatViews.clampLimit("0"));
    assertEquals(1, ChatViews.clampLimit("-5"));
    assertEquals(200, ChatViews.clampLimit("1000"));
    assertEquals(30, ChatViews.clampLimit("30"));
    assertEquals(1, ChatViews.clampLimit("1.5"));
  }

  @Test
  void xemTruocTinNhanCat200KyTu() {
    assertEquals("abc", ChatViews.preview("abc"));
    assertEquals(200, ChatViews.preview("x".repeat(500)).length());
  }

  @Test
  void kiemTraNoiDungTinNhan() {
    ApiException missing = assertThrows(ApiException.class, () -> ChatService.validateContent(new SendMessageRequest(null, null)));
    assertEquals(400, missing.status().value());
    assertEquals(
        List.of("content must be a string", "Nội dung tin nhắn không được để trống"),
        ((Map<?, ?>) missing.body()).get("message"));

    ApiException empty = assertThrows(ApiException.class, () -> ChatService.validateContent(new SendMessageRequest("", null)));
    assertEquals(List.of("Nội dung tin nhắn không được để trống"), empty.body().get("message"));

    assertThrows(ApiException.class, () -> ChatService.validateContent(new SendMessageRequest("x".repeat(2001), null)));
    // Chỉ khoảng trắng qua được validate (IsNotEmpty), service mới báo lỗi sau khi trim
    assertDoesNotThrow(() -> ChatService.validateContent(new SendMessageRequest("   ", null)));
    assertDoesNotThrow(() -> ChatService.validateContent(new SendMessageRequest("x".repeat(2000), null)));
  }

  @Test
  void hinhDangUserShopSanPhamGiongNestJs() {
    tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
    tools.jackson.databind.JsonNode user = json.readTree(
        "{\"id\":\"u1\",\"email\":\"a@b.c\",\"username\":\"a\",\"displayName\":\"A\",\"role\":\"customer\","
            + "\"provider\":\"local\",\"firebaseUid\":\"f\",\"isActive\":true}");
    tools.jackson.databind.JsonNode chat = vn.shopnova.chat.common.UserViews.chatUser(user);
    assertEquals(List.of("id", "username", "displayName", "avatarUrl", "role"), List.copyOf(chat.propertyNames()));
    assertEquals(true, chat.get("avatarUrl").isNull());

    tools.jackson.databind.JsonNode shop = json.readTree(
        "{\"id\":\"s1\",\"name\":\"S\",\"slug\":\"s\",\"ownerId\":\"u\",\"availableBalance\":5}");
    tools.jackson.databind.JsonNode picked = vn.shopnova.chat.common.UserViews.pick(shop, ChatViews.SHOP_FIELDS);
    assertEquals(List.of("id", "name", "slug", "logoUrl", "ratingAvg"), List.copyOf(picked.propertyNames()));
    assertEquals(null, vn.shopnova.chat.common.UserViews.chatUser(null));
  }

  @Test
  void docMemKhiServiceKhacLoi() {
    assertEquals(
        Map.of(),
        vn.shopnova.chat.client.Lookups.soft("x", () -> { throw ApiException.serviceUnavailable("down"); }));
  }
}
