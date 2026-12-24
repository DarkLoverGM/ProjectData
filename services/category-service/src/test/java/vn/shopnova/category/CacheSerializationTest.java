package vn.shopnova.category;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

/**
 * Giá trị cache danh sách danh mục phải đọc lại được bằng đúng serializer của CacheAutoConfiguration
 * (common-messaging). Lưu ý: List bất biến (List.of / Stream.toList()) ở cấp ngoài cùng KHÔNG đọc lại
 * được — vì vậy findAll trả ArrayList.
 */
class CacheSerializationTest {

  private final GenericJacksonJsonRedisSerializer serializer =
      GenericJacksonJsonRedisSerializer.builder().enableUnsafeDefaultTyping().build();

  private static CategoryDto dto(String name, UUID parentId) {
    return new CategoryDto(
        UUID.randomUUID(), Instant.now(), Instant.now(), null, name, name.toLowerCase(), null, null,
        parentId, true, 0,
        new ArrayList<>(List.of(new SpecField("ram", "RAM", "select", "GB", List.of("8", "16"), true, false))));
  }

  @Test
  void categoryTreeListRoundTrips() {
    CategoryDto parent = dto("Cha", null);
    Category c = new Category();
    c.id = UUID.randomUUID();
    c.name = "Con";
    c.slug = "con";
    c.parentId = parent.id();
    c.specFields = List.of(new SpecField("os", "OS", "text", null, null, false, true));
    List<CategoryTreeDto> value = new ArrayList<>();
    value.add(CategoryTreeDto.of(c, parent, new ArrayList<>(List.of(dto("Chau", c.id)))));
    value.add(CategoryTreeDto.of(c, null, new ArrayList<>()));

    Object back = serializer.deserialize(serializer.serialize(value));
    assertEquals(value, back);
  }

  @Test
  void topLevelImmutableListIsNotReadable() {
    // Ghi lại hạn chế của serializer dùng chung (để không ai đổi findAll sang toList()).
    byte[] bytes = serializer.serialize(List.of(dto("A", null)));
    assertThrows(SerializationException.class, () -> serializer.deserialize(bytes));
  }
}
