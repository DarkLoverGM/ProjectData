package vn.shopnova.media.upload;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Lưu / đọc ảnh trong UPLOAD_DIR (thư mục phẳng, tên tệp ngẫu nhiên). */
@Component
public class UploadStorage {

  /** Chỉ chấp nhận tên tệp phẳng an toàn: không '/', không '\', không bắt đầu bằng '.'. */
  private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9_-][A-Za-z0-9._-]{0,199}$");

  private final Path root;
  private final SecureRandom random = new SecureRandom();

  public UploadStorage(MediaProperties props) {
    this.root = Path.of(props.uploadDir()).toAbsolutePath().normalize();
    try {
      Files.createDirectories(root);
    } catch (IOException e) {
      throw new UncheckedIOException("Không tạo được thư mục upload " + root, e);
    }
  }

  public Path root() {
    return root;
  }

  /** {@code <epochMillis>-<12 hex ngẫu nhiên><ext>} giống bản NestJS. */
  public String newFilename(ImageKind kind) {
    byte[] b = new byte[6];
    random.nextBytes(b);
    return System.currentTimeMillis() + "-" + HexFormat.of().formatHex(b) + kind.ext();
  }

  public String save(byte[] content, ImageKind kind) throws IOException {
    Files.createDirectories(root);
    String filename = newFilename(kind);
    Files.write(root.resolve(filename), content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    return filename;
  }

  /**
   * Tìm tệp để phục vụ: tên phải an toàn, nằm ngay trong UPLOAD_DIR, là tệp thường (không phải
   * thư mục / symlink). Trả rỗng cho mọi trường hợp khác (→ 404, không lộ cấu trúc thư mục).
   */
  public Optional<Path> resolve(String filename) {
    if (filename == null || !SAFE_NAME.matcher(filename).matches()) return Optional.empty();
    Path p = root.resolve(filename).normalize();
    if (!p.getParent().equals(root)) return Optional.empty();
    if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
    return Optional.of(p);
  }

  /** Nhận diện lại loại ảnh từ nội dung thật trên đĩa (Content-Type luôn là ảnh). */
  public ImageKind sniff(Path p) throws IOException {
    try (InputStream in = Files.newInputStream(p, LinkOption.NOFOLLOW_LINKS)) {
      byte[] head = in.readNBytes(ImageKind.HEADER_BYTES);
      return ImageKind.detect(head);
    }
  }
}
