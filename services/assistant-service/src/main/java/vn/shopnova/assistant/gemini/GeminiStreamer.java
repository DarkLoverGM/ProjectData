package vn.shopnova.assistant.gemini;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.common.error.ApiException;

/**
 * Gọi {@code streamGenerateContent?alt=sse} và đẩy từng part ngay khi nhận được (port từ
 * streamGemini / hedgedStream bên NestJS): hủy nếu chưa có dữ liệu sau {@code firstChunkMs} hoặc quá
 * {@code totalMs}; request dự phòng song song khi request chính chậm.
 */
public class GeminiStreamer {

  private static final Logger log = LoggerFactory.getLogger(GeminiStreamer.class);

  /** Nhận từng part của model. */
  @FunctionalInterface
  public interface PartSink {
    void accept(ObjectNode part);
  }

  /** Model thắng trong hedging (để các lượt sau giữ đúng model). */
  public static final class Winner {
    public volatile String model;

    public Winner(String model) {
      this.model = model;
    }
  }

  private static final ScheduledExecutorService TIMERS =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread t = new Thread(r, "gemini-timers");
            t.setDaemon(true);
            return t;
          });

  private final GeminiTransport transport;
  private final ObjectMapper mapper;
  private final String baseUrl;
  private final long firstChunkMs;
  private final long totalMs;

  public GeminiStreamer(
      GeminiTransport transport, ObjectMapper mapper, String baseUrl, long firstChunkMs, long totalMs) {
    this.transport = transport;
    this.mapper = mapper;
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.firstChunkMs = firstChunkMs;
    this.totalMs = totalMs;
  }

  public String url(String model) {
    return baseUrl + "/models/" + URLEncoder.encode(model, StandardCharsets.UTF_8).replace("+", "%20")
        + ":streamGenerateContent?alt=sse";
  }

  private static ApiException badGateway(String message) {
    return new ApiException(HttpStatus.BAD_GATEWAY, message);
  }

  /**
   * Gọi 1 model, chặn luồng hiện tại tới khi stream kết thúc. Ném {@link GeminiOverloadedException}
   * (thử lại được) hoặc {@link ApiException} (502).
   */
  public void stream(String apiKey, String model, byte[] body, Cancellation call, PartSink sink) {
    AtomicBoolean gotFirstChunk = new AtomicBoolean();
    ScheduledFuture<?> firstTimer =
        TIMERS.schedule(
            () -> {
              if (!gotFirstChunk.get()) call.cancel();
            },
            firstChunkMs,
            TimeUnit.MILLISECONDS);
    ScheduledFuture<?> totalTimer = TIMERS.schedule(call::cancel, totalMs, TimeUnit.MILLISECONDS);
    try {
      GeminiTransport.Response res;
      try {
        res = transport.post(url(model), apiKey, body, call);
      } catch (IOException | RuntimeException e) {
        throw mapFetchError(e, model, call);
      }

      if (res.status() < 200 || res.status() >= 300) {
        String message = "unknown";
        try {
          StringBuilder sb = new StringBuilder();
          for (String l; (l = res.lines().readLine()) != null; ) sb.append(l);
          JsonNode err = mapper.readTree(sb.toString()).path("error").path("message");
          if (err.isString()) message = err.asString();
        } catch (IOException | RuntimeException ignored) {
          // body không đọc được
        }
        log.error("Gemini error {} ({}): {}", res.status(), model, message);
        if (List.of(429, 500, 503, 504).contains(res.status())) {
          throw new GeminiOverloadedException("Gemini " + res.status());
        }
        throw badGateway("Trợ lý AI gặp lỗi, vui lòng thử lại");
      }

      boolean blocked = false;
      boolean yieldedAny = false;
      boolean finished = false;
      StringBuilder data = new StringBuilder();
      for (; ; ) {
        String line;
        try {
          line = res.lines().readLine();
        } catch (IOException | RuntimeException e) {
          throw mapFetchError(e, model, call);
        }
        if (line == null) break;
        gotFirstChunk.set(true);
        if (!line.isEmpty()) {
          // Gemini ngăn cách sự kiện SSE bằng dòng trống (CRLF)
          if (line.startsWith("data:")) data.append(line.substring(5).trim());
          continue;
        }
        if (data.isEmpty()) continue;
        String dataLine = data.toString();
        data.setLength(0);
        JsonNode event;
        try {
          event = mapper.readTree(dataLine);
        } catch (RuntimeException e) {
          continue;
        }
        if (event.has("error") && !event.get("error").isNull()) {
          // Gemini báo lỗi giữa chừng (VD quá tải) ngay trong stream
          JsonNode err = event.get("error");
          log.error(
              "Gemini stream error {} ({}): {}",
              err.path("code").asString(""),
              model,
              err.path("message").asString("unknown"));
          throw new GeminiOverloadedException("Gemini stream error");
        }
        if (event.path("promptFeedback").hasNonNull("blockReason")) blocked = true;
        JsonNode cand = event.path("candidates").path(0);
        if (cand.hasNonNull("finishReason")) finished = true;
        for (JsonNode part : cand.path("content").path("parts")) {
          if (part instanceof ObjectNode obj) {
            yieldedAny = true;
            sink.accept(obj);
          }
        }
      }
      if (!yieldedAny && blocked) {
        sink.accept(mapper.createObjectNode().put("text", "Xin lỗi, mình không thể hỗ trợ yêu cầu này."));
        return;
      }
      // Stream đóng mà chưa có finishReason -> câu trả lời bị cắt ngang
      if (!finished) {
        log.warn("Gemini stream bị ngắt giữa chừng ({})", model);
        throw new GeminiOverloadedException("Gemini stream interrupted");
      }
    } finally {
      firstTimer.cancel(false);
      totalTimer.cancel(false);
      // Giải phóng kết nối nếu bên gọi dừng sớm (VD request thua trong hedging)
      call.cancel();
    }
  }

  private RuntimeException mapFetchError(Exception err, String model, Cancellation call) {
    if (err instanceof GeminiOverloadedException || err instanceof ApiException) return (RuntimeException) err;
    if (call.isCancelled()) {
      log.warn("Gemini timeout ({})", model);
      return new GeminiTimeoutException("Gemini timeout");
    }
    log.error("Gemini request failed ({}): {}", model, err.getMessage());
    return badGateway("Không kết nối được tới trợ lý AI");
  }

  // ---------------------------------------------------------------- hedging

  private static final Object DONE = new Object();

  /** 1 request đang chạy trên virtual thread riêng; part được đưa vào hàng đợi. */
  private final class Racer {
    final String model;
    final Cancellation cancel = new Cancellation();
    final LinkedBlockingQueue<Object> events = new LinkedBlockingQueue<>();
    /** Sự kiện đầu tiên: part hoặc DONE; lỗi = completeExceptionally */
    final CompletableFuture<Object> first = new CompletableFuture<>();

    Racer(String apiKey, String model, byte[] body) {
      this.model = model;
      Thread.ofVirtual()
          .name("gemini-" + model)
          .start(
              () -> {
                try {
                  stream(
                      apiKey,
                      model,
                      body,
                      cancel,
                      part -> {
                        first.complete(part);
                        events.add(part);
                      });
                  first.complete(DONE);
                  events.add(DONE);
                } catch (Throwable t) {
                  first.completeExceptionally(t);
                  events.add(t);
                }
              });
    }
  }

  private static RuntimeException unwrap(Throwable t) {
    Throwable c = t instanceof ExecutionException && t.getCause() != null ? t.getCause() : t;
    if (c instanceof RuntimeException re) return re;
    return new IllegalStateException(c);
  }

  private static RuntimeException interrupted() {
    Thread.currentThread().interrupt();
    return ApiException.serviceUnavailable("Trợ lý AI đang quá tải, vui lòng thử lại sau ít phút");
  }

  /**
   * Gửi request tới model chính; nếu sau {@code hedgeMs} chưa có dữ liệu đầu tiên thì gửi thêm 1
   * request song song tới {@code hedgeModel}. Request nào có dữ liệu trước thì dùng, request còn lại bị
   * hủy. {@code hedgeMs < 0} = không hedging (lúc đông).
   */
  public void hedgedStream(
      String apiKey, String model, String hedgeModel, byte[] body, long hedgeMs, Winner winner, PartSink sink) {
    List<Racer> racers = new ArrayList<>();
    Racer picked = null;
    try {
      Racer main = new Racer(apiKey, model, body);
      racers.add(main);
      try {
        if (hedgeMs < 0) main.first.get();
        else main.first.get(hedgeMs, TimeUnit.MILLISECONDS);
        picked = main;
      } catch (TimeoutException slow) {
        log.warn("Gemini {} chậm >{}ms, gửi thêm request song song tới {}", model, hedgeMs, hedgeModel);
        Racer hedge = new Racer(apiKey, hedgeModel, body);
        racers.add(hedge);
        picked = firstSuccessful(racers);
      } catch (ExecutionException e) {
        throw unwrap(e);
      } catch (InterruptedException e) {
        throw interrupted();
      }
      for (Racer rc : racers) if (rc != picked) rc.cancel.cancel();
      winner.model = picked.model;

      for (; ; ) {
        Object ev;
        try {
          ev = picked.events.take();
        } catch (InterruptedException e) {
          throw interrupted();
        }
        if (ev == DONE) return;
        if (ev instanceof Throwable t) throw unwrap(t);
        sink.accept((ObjectNode) ev);
      }
    } finally {
      for (Racer rc : racers) rc.cancel.cancel();
    }
  }

  /** Như Promise.any: racer đầu tiên có dữ liệu; tất cả lỗi thì ném lỗi của racer đầu. */
  private Racer firstSuccessful(List<Racer> racers) {
    CompletableFuture<Racer> win = new CompletableFuture<>();
    AtomicInteger failures = new AtomicInteger();
    for (Racer rc : racers) {
      rc.first.whenComplete(
          (v, ex) -> {
            if (ex == null) {
              win.complete(rc);
            } else if (failures.incrementAndGet() == racers.size()) {
              Throwable firstErr;
              try {
                firstErr = racers.get(0).first.exceptionNow();
              } catch (IllegalStateException e) {
                firstErr = ex;
              }
              win.completeExceptionally(firstErr);
            }
          });
    }
    try {
      return win.get();
    } catch (ExecutionException e) {
      throw unwrap(e);
    } catch (InterruptedException e) {
      throw interrupted();
    }
  }
}
