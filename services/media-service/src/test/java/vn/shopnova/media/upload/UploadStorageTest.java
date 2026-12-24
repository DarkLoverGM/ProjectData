package vn.shopnova.media.upload;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadStorageTest {

  @TempDir Path dir;

  @Test
  void luuVaTimLaiTepVoiTenNgauNhien() throws Exception {
    UploadStorage storage = new UploadStorage(new MediaProperties(dir.toString(), null));
    byte[] png = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0};
    String name = storage.save(png, ImageKind.PNG);
    assertTrue(name.matches("^\\d+-[0-9a-f]{12}\\.png$"), name);
    assertTrue(storage.resolve(name).isPresent());
    assertEquals(ImageKind.PNG, storage.sniff(storage.resolve(name).get()));
  }

  @Test
  void khongChoDiRaNgoaiThuMucHoacDocThuMuc() throws Exception {
    Files.writeString(dir.getParent().resolve("secret.png"), "x");
    Files.createDirectories(dir.resolve("sub"));
    UploadStorage storage = new UploadStorage(new MediaProperties(dir.toString(), null));
    assertTrue(storage.resolve("../secret.png").isEmpty());
    assertTrue(storage.resolve("..").isEmpty());
    assertTrue(storage.resolve(".").isEmpty());
    assertTrue(storage.resolve("sub").isEmpty());
    assertTrue(storage.resolve("sub/x.png").isEmpty());
    assertTrue(storage.resolve("..\\secret.png").isEmpty());
    assertTrue(storage.resolve("").isEmpty());
    assertTrue(storage.resolve("missing.png").isEmpty());
  }
}
