package vn.shopnova.media.upload;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.error.ApiException;

/**
 * Phục vụ ảnh đã upload tại {@code GET /uploads/{filename}} (public, thay cho useStaticAssets).
 * Tên tệp là ngẫu nhiên và không bao giờ bị ghi đè nên cho cache dài hạn ({@code immutable}).
 * Không liệt kê thư mục, không cho đi ra ngoài UPLOAD_DIR, chỉ phục vụ tệp có nội dung là ảnh.
 */
@RestController
public class UploadFileController {

  private static final CacheControl LONG_CACHE =
      CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

  private final UploadStorage storage;

  public UploadFileController(UploadStorage storage) {
    this.storage = storage;
  }

  @GetMapping("/uploads/{filename}")
  public ResponseEntity<Resource> serve(@PathVariable String filename, HttpServletRequest req)
      throws IOException {
    Path path = storage.resolve(filename).orElseThrow(() -> notFound(req));
    ImageKind kind = storage.sniff(path);
    if (kind == null) throw notFound(req);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(kind.mime()))
        .cacheControl(LONG_CACHE)
        .lastModified(Files.getLastModifiedTime(path).toMillis())
        .header("Content-Disposition", "inline")
        .body(new FileSystemResource(path));
  }

  private static ApiException notFound(HttpServletRequest req) {
    return ApiException.notFound("Cannot " + req.getMethod() + " " + req.getRequestURI());
  }
}
