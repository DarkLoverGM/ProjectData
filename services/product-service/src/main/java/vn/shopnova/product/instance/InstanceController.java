package vn.shopnova.product.instance;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.shopnova.common.auth.Public;

/**
 * Lab 06 – minh họa Load Balancing và Config Server.
 *
 * <ul>
 *   <li>{@code GET /api/products/instance}: instance nào (host + cổng) đã xử lý request. Gọi nhiều lần
 *       qua gateway ({@code lb://product-service}) khi chạy 2 instance sẽ thấy kết quả luân phiên.
 *   <li>{@code GET /api/products/message}: giá trị {@code app.message} lấy từ
 *       {@code config-repo/product-service.yml}; sửa file rồi {@code POST /actuator/refresh} là đổi ngay
 *       (nhờ {@link RefreshScope}), không cần khởi động lại.
 * </ul>
 *
 * Đường dẫn literal được ưu tiên hơn {@code /api/products/{idOrSlug}} nên không đụng route chi tiết sản phẩm.
 */
@Public
@RefreshScope
@RestController
@RequestMapping("/api/products")
public class InstanceController {

  private static final String HOST = resolveHost();

  @Value("${spring.application.name}")
  private String appName;

  @Value("${app.message:Welcome to Product Service}")
  private String message;

  @GetMapping(value = "/instance", produces = "text/plain;charset=UTF-8")
  public String instance(HttpServletRequest request) {
    // getLocalPort(): cổng thật của instance (đúng cả khi chạy với --server.port / PORT khác nhau)
    return "Product Service - Port: " + request.getLocalPort() + " - Host: " + HOST + " (" + appName + ")";
  }

  @GetMapping(value = "/message", produces = "text/plain;charset=UTF-8")
  public String message() {
    return message;
  }

  private static String resolveHost() {
    try {
      InetAddress local = InetAddress.getLocalHost();
      return local.getHostName() + "/" + local.getHostAddress();
    } catch (UnknownHostException e) {
      return "unknown";
    }
  }
}
