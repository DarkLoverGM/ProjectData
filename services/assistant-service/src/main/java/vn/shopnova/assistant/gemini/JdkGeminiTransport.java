package vn.shopnova.assistant.gemini;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * Gọi Gemini bằng {@link java.net.http.HttpClient} riêng (KHÔNG dùng RestClient.Builder load-balanced
 * của common-web vì bean đó gắn secret nội bộ). Body SSE được đẩy từng dòng vào {@link LineQueue}.
 */
public class JdkGeminiTransport implements GeminiTransport {

  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  @Override
  public Response post(String url, String apiKey, byte[] body, Cancellation cancel) throws IOException {
    HttpRequest req =
        HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", apiKey)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body))
            .build();
    LineQueue lines = new LineQueue();
    CompletableFuture<Integer> status = new CompletableFuture<>();
    HttpResponse.BodyHandler<Void> handler =
        info -> {
          status.complete(info.statusCode());
          return HttpResponse.BodySubscribers.fromLineSubscriber(lines, s -> null, StandardCharsets.UTF_8, null);
        };
    CompletableFuture<HttpResponse<Void>> call = client.sendAsync(req, handler);
    call.whenComplete(
        (r, ex) -> {
          if (ex != null) {
            status.completeExceptionally(ex);
            lines.onError(ex);
          }
        });
    cancel.onCancel(
        () -> {
          status.completeExceptionally(new IOException("cancelled"));
          lines.cancel();
          call.cancel(true);
        });
    try {
      return new Response(status.get(), lines);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      cancel.cancel();
      throw new IOException("interrupted", e);
    } catch (ExecutionException | CancellationException e) {
      Throwable c = e.getCause() != null ? e.getCause() : e;
      throw c instanceof IOException io ? io : new IOException(c.getMessage(), c);
    }
  }
}
