package vn.shopnova.notification.socket;

import com.corundumstudio.socketio.protocol.JacksonJsonSupport;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JsonSupport mặc định của netty-socketio đặt {@code NON_NULL} → field null bị bỏ khỏi payload
 * (vd {@code avatarUrl: null}, {@code handledById: null}). Socket.IO của NestJS dùng JSON.stringify nên
 * giữ nguyên null — lớp này trả lại hành vi đó để frontend nhận đúng hình dạng như response HTTP.
 */
public class NullKeepingJsonSupport extends JacksonJsonSupport {

  @Override
  protected void init(ObjectMapper objectMapper) {
    super.init(objectMapper);
    objectMapper.setSerializationInclusion(JsonInclude.Include.ALWAYS);
  }
}
