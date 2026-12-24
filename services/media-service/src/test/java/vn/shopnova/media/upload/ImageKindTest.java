package vn.shopnova.media.upload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Bản JUnit của backend/src/uploads/image-signature.spec.ts. */
class ImageKindTest {

  private static byte[] bytes(int... b) {
    byte[] out = new byte[b.length];
    for (int i = 0; i < b.length; i++) out[i] = (byte) b[i];
    return out;
  }

  private static byte[] latin1(String s) {
    return s.getBytes(StandardCharsets.ISO_8859_1);
  }

  @Test
  void nhanDienDungCacDinhDangAnhHoTro() {
    assertEquals(ImageKind.JPEG, ImageKind.detect(bytes(0xff, 0xd8, 0xff, 0xe0, 0, 0)));
    assertEquals(ImageKind.PNG, ImageKind.detect(bytes(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0)));
    assertEquals(ImageKind.GIF, ImageKind.detect(latin1("GIF89a......")));
    assertEquals(ImageKind.GIF, ImageKind.detect(latin1("GIF87a......")));
    assertEquals(ImageKind.WEBP, ImageKind.detect(latin1("RIFF\u0010\u0000\u0000\u0000WEBPVP8 ")));
    assertEquals("jpeg", ImageKind.JPEG.id());
    assertEquals(".jpg", ImageKind.JPEG.ext());
    assertEquals("image/webp", ImageKind.WEBP.mime());
  }

  @Test
  void tuChoiHtmlSvgScriptDoiDuoiThanhAnh() {
    assertNull(ImageKind.detect(latin1("<script>alert(1)</script>")));
    assertNull(ImageKind.detect(latin1("<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"alert(1)\"/>")));
    assertNull(ImageKind.detect(latin1("<!DOCTYPE html><html>")));
    // RIFF nhưng không phải WEBP (ví dụ WAV/AVI)
    assertNull(ImageKind.detect(latin1("RIFF\u0010\u0000\u0000\u0000WAVEfmt ")));
  }

  @Test
  void tuChoiTepRongHoacQuaNgan() {
    assertNull(ImageKind.detect(new byte[0]));
    assertNull(ImageKind.detect(bytes(0xff, 0xd8)));
    assertNull(ImageKind.detect(bytes(0x89, 0x50, 0x4e, 0x47)));
    assertNull(ImageKind.detect((byte[]) null));
  }

  @Test
  void chiXetSoByteDuocChiDinh() {
    byte[] png = bytes(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0);
    assertEquals(ImageKind.PNG, ImageKind.detect(png, 8));
    assertNull(ImageKind.detect(png, 7));
  }
}
