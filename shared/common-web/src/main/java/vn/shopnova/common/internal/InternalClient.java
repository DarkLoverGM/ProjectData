package vn.shopnova.common.internal;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import vn.shopnova.common.error.ApiException;
import vn.shopnova.common.error.ErrorBodies;

/**
 * Client gọi API nội bộ của service khác qua Eureka + load balancer:
 * {@code internal.service("catalog-service").get("/internal/products/{id}", Product.class, id)}.
 *
 * <p>Lỗi 4xx của service đích được ném lại nguyên trạng (cùng status + message) để
 * client cuối nhận đúng thông báo; mất kết nối / 5xx thành 503.
 */
public class InternalClient {
  private static final Logger log = LoggerFactory.getLogger(InternalClient.class);

  private final RestClient.Builder builder;
  private final Map<String, RestClient> clients = new java.util.concurrent.ConcurrentHashMap<>();

  public InternalClient(RestClient.Builder loadBalancedBuilder) {
    this.builder = loadBalancedBuilder;
  }

  /** RestClient gốc tới service (base URL {@code http://<serviceId>}), đã gắn header nội bộ. */
  public RestClient raw(String serviceId) {
    return clients.computeIfAbsent(serviceId, id -> builder.clone().baseUrl("http://" + id).build());
  }

  public Target service(String serviceId) {
    return new Target(serviceId, raw(serviceId));
  }

  public static final class Target {
    private final String serviceId;
    private final RestClient client;

    Target(String serviceId, RestClient client) {
      this.serviceId = serviceId;
      this.client = client;
    }

    public <T> T get(String uri, Class<T> type, Object... vars) {
      return call(c -> c.get().uri(uri, vars).retrieve().body(type));
    }

    public <T> T get(String uri, ParameterizedTypeReference<T> type, Object... vars) {
      return call(c -> c.get().uri(uri, vars).retrieve().body(type));
    }

    public <T> T post(String uri, Object body, Class<T> type, Object... vars) {
      return call(c -> c.post().uri(uri, vars).body(body == null ? Map.of() : body).retrieve().body(type));
    }

    public <T> T post(String uri, Object body, ParameterizedTypeReference<T> type, Object... vars) {
      return call(c -> c.post().uri(uri, vars).body(body == null ? Map.of() : body).retrieve().body(type));
    }

    public <T> T patch(String uri, Object body, Class<T> type, Object... vars) {
      return call(c -> c.patch().uri(uri, vars).body(body == null ? Map.of() : body).retrieve().body(type));
    }

    public void delete(String uri, Object... vars) {
      call(c -> c.delete().uri(uri, vars).retrieve().toBodilessEntity());
    }

    /** Thực thi tùy ý với RestClient, có chuyển đổi lỗi như các hàm trên. */
    public <T> T call(Function<RestClient, T> fn) {
      try {
        return fn.apply(client);
      } catch (RestClientResponseException e) {
        throw translate(e);
      } catch (ResourceAccessException e) {
        log.warn("Gọi {} thất bại (không kết nối được): {}", serviceId, e.getMessage());
        throw ApiException.serviceUnavailable(
            "Dịch vụ " + serviceId + " tạm thời không khả dụng, vui lòng thử lại sau.");
      } catch (IllegalStateException e) {
        // LoadBalancer không tìm thấy instance nào
        log.warn("Gọi {} thất bại (không có instance khả dụng): {}", serviceId, e.getMessage());
        throw ApiException.serviceUnavailable(
            "Dịch vụ " + serviceId + " tạm thời không khả dụng, vui lòng thử lại sau.");
      }
    }

    @SuppressWarnings("unchecked")
    private ApiException translate(RestClientResponseException e) {
      HttpStatusCode code = e.getStatusCode();
      if (code.is5xxServerError()) {
        log.warn("{} trả lỗi {}", serviceId, code.value());
        return ApiException.serviceUnavailable(
            "Dịch vụ " + serviceId + " gặp lỗi, vui lòng thử lại sau.");
      }
      HttpStatus status = HttpStatus.resolve(code.value());
      if (status == null) status = HttpStatus.BAD_REQUEST;
      Map<String, Object> body;
      try {
        body = e.getResponseBodyAs(LinkedHashMap.class);
      } catch (RuntimeException ignored) {
        body = null;
      }
      if (body == null) body = ErrorBodies.of(status, e.getStatusText());
      Object msg = body.get("message");
      return ApiException.withBody(status, msg == null ? status.getReasonPhrase() : msg.toString(), body);
    }
  }
}
