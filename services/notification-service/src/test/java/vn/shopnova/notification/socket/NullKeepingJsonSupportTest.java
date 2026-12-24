package vn.shopnova.notification.socket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NullKeepingJsonSupportTest {

  @Test
  void giuFieldNullNhuJsonStringify() throws Exception {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("id", "c1");
    data.put("handledById", null);
    var buf = Unpooled.buffer();
    new NullKeepingJsonSupport().writeValue(new ByteBufOutputStream(buf), data);
    assertEquals("{\"id\":\"c1\",\"handledById\":null}", buf.toString(StandardCharsets.UTF_8));
  }
}
