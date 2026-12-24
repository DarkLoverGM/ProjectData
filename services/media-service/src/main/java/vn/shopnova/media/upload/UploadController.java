package vn.shopnova.media.upload;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import vn.shopnova.common.error.ApiException;

/**
 * {@code POST /api/uploads} (multipart, field {@code file}, tối đa 5MB) — cần đăng nhập như bản
 * NestJS (controller không có @Public).
 */
@RestController
@RequestMapping("/api/uploads")
public class UploadController {

  private final UploadStorage storage;
  private final MediaProperties props;

  public UploadController(UploadStorage storage, MediaProperties props) {
    this.storage = storage;
    this.props = props;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> upload(
      @RequestParam(value = "file", required = false) MultipartFile file, HttpServletRequest req)
      throws IOException {
    if (file == null || file.isEmpty()) {
      throw ApiException.badRequest("Vui lòng chọn tệp hình ảnh để tải lên");
    }

    // Xác định loại ảnh theo nội dung thật của tệp, không theo mimetype/tên tệp client gửi.
    // Đuôi tệp lưu trên đĩa lấy theo loại thật, nên tệp luôn được phục vụ với Content-Type ảnh.
    byte[] bytes = file.getBytes();
    ImageKind kind = ImageKind.detect(bytes);
    if (kind == null) {
      throw ApiException.badRequest("Chỉ hỗ trợ tệp hình ảnh (JPG, PNG, WEBP, GIF)");
    }

    String filename = storage.save(bytes, kind);
    String baseUrl =
        props.publicBaseUrl() != null
            ? props.publicBaseUrl()
            : ServletUriComponentsBuilder.fromContextPath(req).replacePath(null).replaceQuery(null).build().toUriString();

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("url", baseUrl + "/uploads/" + filename);
    body.put("filename", filename);
    body.put("size", file.getSize());
    body.put("mimetype", kind.mime());
    return body;
  }

}
