package vn.shopnova.campaign.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SlugsTest {

  @Test
  void slugifyVietnamese() {
    assertThat(Slugs.slugify("Điện thoại Đẹp & Rẻ!!")).isEqualTo("dien-thoai-dep-re");
    assertThat(Slugs.slugify("  --Laptop   Gaming-- ")).isEqualTo("laptop-gaming");
    assertThat(Slugs.slugify("!!!")).isEmpty();
  }

  @Test
  void urls() {
    assertThat(HttpUrl.Validator.isUrl("http://localhost:3000/uploads/a.png", false)).isTrue();
    assertThat(HttpUrl.Validator.isUrl("http://localhost:3000/uploads/a.png", true)).isFalse();
    assertThat(HttpUrl.Validator.isUrl("https://example.com/x", true)).isTrue();
    assertThat(HttpUrl.Validator.isUrl("example.com", true)).isTrue();
    assertThat(HttpUrl.Validator.isUrl("not a url", false)).isFalse();
    assertThat(HttpUrl.Validator.isUrl("javascript:alert(1)", false)).isFalse();
  }
}
