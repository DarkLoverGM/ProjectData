package vn.shopnova.assistant.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.assistant.config.AssistantProperties;
import vn.shopnova.assistant.gemini.Cancellation;
import vn.shopnova.assistant.gemini.GeminiStreamer;
import vn.shopnova.assistant.gemini.GeminiTransport;
import vn.shopnova.assistant.gemini.LineQueue;
import vn.shopnova.common.error.ApiException;

/** Port của assistant.service.spec.ts: Gemini (fetch) và công cụ được giả lập. */
class AssistantServiceTest {

  static final ObjectMapper MAPPER = JsonMapper.builder().build();

  /** Một lần gọi Gemini mà service đã thực hiện. */
  record Call(String url, JsonNode body, Cancellation cancel) {}

  /** Giả lập transport: mỗi lần gọi lấy handler kế tiếp (handler cuối dùng lại cho các lần sau). */
  static final class FakeTransport implements GeminiTransport {
    final List<Call> calls = new CopyOnWriteArrayList<>();
    final List<Function<Call, Response>> handlers = new ArrayList<>();

    FakeTransport then(Function<Call, Response> h) {
      handlers.add(h);
      return this;
    }

    @Override
    public Response post(String url, String apiKey, byte[] body, Cancellation cancel) throws IOException {
      Call call = new Call(url, MAPPER.readTree(new String(body, StandardCharsets.UTF_8)), cancel);
      int i;
      synchronized (this) {
        calls.add(call);
        i = Math.min(calls.size() - 1, handlers.size() - 1);
      }
      try {
        return handlers.get(i).apply(call);
      } catch (UncheckedAbort e) {
        throw new IOException("aborted");
      }
    }
  }

  static final class UncheckedAbort extends RuntimeException {}

  /** Giả lập phản hồi streamGenerateContent?alt=sse (part cuối kèm finishReason). */
  static GeminiTransport.Response geminiReply(Object... parts) {
    LineQueue q = new LineQueue();
    for (int i = 0; i < parts.length; i++) {
      ObjectNode cand = MAPPER.createObjectNode();
      ObjectNode content = cand.putObject("content");
      content.put("role", "model");
      content.putArray("parts").add(MAPPER.valueToTree(parts[i]));
      if (i == parts.length - 1) cand.put("finishReason", "STOP");
      ObjectNode ev = MAPPER.createObjectNode();
      ev.putArray("candidates").add(cand);
      q.push("data: " + ev);
      q.push("");
    }
    q.complete();
    return new GeminiTransport.Response(200, q);
  }

  static Map<String, Object> text(String t) {
    return Map.of("text", t);
  }

  /** Công cụ giả: propose_action thêm nút hủy đơn, công cụ khác thu thập 1 sản phẩm. */
  static final class FakeTools implements AssistantToolExecutor {
    final List<Object[]> executed = new CopyOnWriteArrayList<>();

    @Override
    public Object execute(String name, ObjectNode args, ToolContext ctx) {
      executed.add(new Object[] {name, args, ctx});
      if (name.equals("propose_action")) {
        ctx.addAction(
            new java.util.LinkedHashMap<>(
                Map.of("type", "cancel_order", "label", "Hủy đơn ORD-1", "orderId", "o1", "orderCode", "ORD-1")));
        return Map.of("ok", true);
      }
      ctx.collect(new ProductCard("p1", "tai-nghe", "Tai nghe", 300000, null, null, 4.5, 3));
      return Map.of("count", 1, "items", List.of(Map.of("id", "p1", "name", "Tai nghe")));
    }

    @Override
    public JsonNode prefetch(String question, ToolContext ctx, List<ChatMessage> history) {
      return null;
    }
  }

  static final AssistantService.Timings FAST = new AssistantService.Timings(10_000, 300, 350, 30_000, 10);

  record Setup(AssistantService service, FakeTransport transport, FakeTools tools) {}

  static Setup makeService(String apiKey, String maxConcurrent, FakeTransport transport) {
    AssistantProperties props = new AssistantProperties(apiKey, null, null, maxConcurrent, "http://gemini.test");
    FakeTools tools = new FakeTools();
    GeminiStreamer streamer =
        new GeminiStreamer(transport, MAPPER, props.baseUrl(), FAST.firstChunkMs(), FAST.totalMs());
    return new Setup(
        new AssistantService(props, tools, streamer, MAPPER, new Prompts(MAPPER), FAST), transport, tools);
  }

  static List<ChatMessage> user(String text) {
    return List.of(new ChatMessage("user", text));
  }

  static List<Map<String, Object>> stream(AssistantService s, List<ChatMessage> messages, String userId) {
    List<Map<String, Object>> events = new ArrayList<>();
    s.chatStream(messages, userId, events::add);
    return events;
  }

  @Test
  void rejectsNewChatsWith503WhenConcurrencyLimitIsReached() throws Exception {
    CompletableFuture<GeminiTransport.Response> release = new CompletableFuture<>();
    FakeTransport t =
        new FakeTransport().then(c -> release.join()).then(c -> geminiReply(text("OK")));
    Setup s = makeService("key", "1", t);

    CompletableFuture<Map<String, Object>> first =
        CompletableFuture.supplyAsync(() -> s.service().chat(user("câu 1"), null));
    long deadline = System.currentTimeMillis() + 5_000;
    while (t.calls.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(10);
    assertThat(t.calls).hasSize(1);

    assertThatThrownBy(() -> s.service().chat(user("câu 2"), null))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

    release.complete(geminiReply(text("Xong")));
    assertThat(first.get(5, TimeUnit.SECONDS).get("reply")).isEqualTo("Xong");
    // Đã giải phóng chỗ -> chat tiếp được
    assertThat(s.service().chat(user("câu 3"), null).get("reply")).isEqualTo("OK");
  }

  @Test
  void resetsPartialTextAndRetriesWhenTheStreamBreaksMidAnswer() {
    FakeTransport t =
        new FakeTransport()
            .then(
                c -> {
                  LineQueue q = new LineQueue();
                  q.push("data: {\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"D\"}]}}]}");
                  q.push("");
                  q.push("data: {\"error\":{\"code\":503,\"message\":\"overloaded\"}}");
                  q.push("");
                  q.complete();
                  return new GeminiTransport.Response(200, q);
                })
            .then(c -> geminiReply(text("Đầy đủ")));
    Setup s = makeService("key", null, t);
    List<Map<String, Object>> events = stream(s.service(), user("xin chào"), null);
    assertThat(events).extracting(e -> e.get("type")).containsExactly("delta", "reset", "delta", "done");
    assertThat(events.get(1).get("text")).isEqualTo("");
    assertThat(events.get(3).get("reply")).isEqualTo("Đầy đủ");
  }

  @Test
  void returnsProposedActionsAndDoesNotCacheThem() {
    Function<Call, GeminiTransport.Response> call =
        c ->
            geminiReply(
                Map.of(
                    "functionCall",
                    Map.of("name", "propose_action", "args", Map.of("action", "cancel_order", "orderCode", "ORD-1"))));
    FakeTransport t =
        new FakeTransport()
            .then(call)
            .then(c -> geminiReply(text("Bấm nút để hủy đơn")))
            .then(call)
            .then(c -> geminiReply(text("Bấm nút để hủy đơn")));
    Setup s = makeService("key", null, t);
    Map<String, Object> res = s.service().chat(user("hủy đơn ORD-1"), "user-1");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> actions = (List<Map<String, Object>>) res.get("actions");
    assertThat(actions).hasSize(1);
    assertThat(actions.get(0)).containsEntry("type", "cancel_order").containsEntry("orderCode", "ORD-1");
    assertThat(res.get("reply")).isEqualTo("Bấm nút để hủy đơn");
    s.service().chat(user("hủy đơn ORD-1"), "user-1");
    assertThat(t.calls).hasSize(4);
  }

  @Test
  void throws503WhenGeminiApiKeyIsMissing() {
    Setup s = makeService(null, null, new FakeTransport());
    assertThatThrownBy(() -> s.service().chat(user("hi"), null))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
  }

  @Test
  void rejectsWhenLastMessageIsNotFromUser() {
    Setup s = makeService("key", null, new FakeTransport());
    assertThatThrownBy(
            () -> s.service().chat(List.of(new ChatMessage("user", "a"), new ChatMessage("model", "b")), null))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.getMessage()).isEqualTo("Tin nhắn cuối phải là của người dùng"));
  }

  @Test
  void runsAToolCallThenReturnsTextWithCollectedProducts() {
    FakeTransport t =
        new FakeTransport()
            .then(
                c ->
                    geminiReply(
                        Map.of(
                            "functionCall",
                            Map.of("name", "search_products", "args", Map.of("keyword", "tai nghe")),
                            "thoughtSignature",
                            "sig")))
            .then(c -> geminiReply(text("Gợi ý: **Tai nghe**")));
    Setup s = makeService("key", null, t);
    Map<String, Object> res =
        s.service()
            .chat(List.of(new ChatMessage("model", "Xin chào"), new ChatMessage("user", "tai nghe")), "user-1");

    assertThat(s.tools().executed).hasSize(1);
    Object[] ex = s.tools().executed.get(0);
    assertThat(ex[0]).isEqualTo("search_products");
    assertThat(((JsonNode) ex[1]).get("keyword").asString()).isEqualTo("tai nghe");
    assertThat(((ToolContext) ex[2]).userId()).isEqualTo("user-1");
    assertThat(res.get("reply")).isEqualTo("Gợi ý: **Tai nghe**");
    assertThat(t.calls.get(0).url()).contains(":streamGenerateContent?alt=sse");
    @SuppressWarnings("unchecked")
    List<ProductCard> products = (List<ProductCard>) res.get("products");
    assertThat(products).extracting(ProductCard::id).containsExactly("p1");

    JsonNode second = t.calls.get(1).body();
    // tin model đầu bị bỏ; lượt model (kèm signature) + function response được thêm vào
    assertThat(second.at("/contents/0/role").asString()).isEqualTo("user");
    assertThat(second.at("/contents/1/parts/0/thoughtSignature").asString()).isEqualTo("sig");
    assertThat(second.at("/contents/2/parts/0/functionResponse/name").asString()).isEqualTo("search_products");
    assertThat(second.at("/toolConfig/functionCallingConfig/mode").asString()).isEqualTo("AUTO");
    assertThat(second.at("/systemInstruction/parts/0/text").asString())
        .startsWith("Bạn là \"Nova\"")
        .contains("Người dùng hiện tại: đã đăng nhập.");
    assertThat(second.at("/tools/0/functionDeclarations").size()).isEqualTo(13);
  }

  @Test
  void streamsDeltasAndServesRepeatedGeneralQuestionsFromCache() {
    FakeTransport t = new FakeTransport().then(c -> geminiReply(text("Có "), text("COD và VietQR.")));
    Setup s = makeService("key", null, t);
    List<ChatMessage> dto = user("Thanh toán thế nào?");

    List<Map<String, Object>> events = stream(s.service(), dto, null);
    assertThat(events.stream().filter(e -> "delta".equals(e.get("type"))).map(e -> e.get("text")))
        .containsExactly("Có ", "COD và VietQR.");
    assertThat(events.get(events.size() - 1))
        .containsEntry("type", "done")
        .containsEntry("reply", "Có COD và VietQR.");

    assertThat(s.service().chat(dto, null).get("reply")).isEqualTo("Có COD và VietQR.");
    assertThat(t.calls).hasSize(1);
  }

  @Test
  void firesAParallelRequestWhenTheFirstIsSlowAndAbortsTheLoser() {
    AtomicBoolean firstAborted = new AtomicBoolean();
    FakeTransport t =
        new FakeTransport()
            // Request 1: treo cho tới khi bị hủy
            .then(
                c -> {
                  CountDownLatch latch = new CountDownLatch(1);
                  c.cancel()
                      .onCancel(
                          () -> {
                            firstAborted.set(true);
                            latch.countDown();
                          });
                  try {
                    latch.await();
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  throw new UncheckedAbort();
                })
            // Request 2 (dự phòng): trả lời ngay
            .then(c -> geminiReply(text("Xin chào!")));
    Setup s = makeService("key", null, t);
    long startedAt = System.currentTimeMillis();
    Map<String, Object> res = s.service().chat(user("hello there"), null);
    assertThat(res.get("reply")).isEqualTo("Xin chào!");
    assertThat(t.calls).hasSize(2);
    // lượt đầu: request dự phòng gửi tới model dự phòng
    assertThat(t.calls.get(1).url()).contains("gemini-3.1-flash-lite");
    long deadline = System.currentTimeMillis() + 2_000;
    while (!firstAborted.get() && System.currentTimeMillis() < deadline) Thread.onSpinWait();
    assertThat(firstAborted).isTrue();
    assertThat(System.currentTimeMillis() - startedAt).isLessThan(5_000);
  }

  @Test
  void switchesToFallbackModelAfterTwoOverloadedAttempts() {
    FakeTransport t =
        new FakeTransport()
            .then(c -> new GeminiTransport.Response(503, emptyLines()))
            .then(c -> new GeminiTransport.Response(503, emptyLines()))
            .then(c -> geminiReply(text("Đã trả lời")));
    Setup s = makeService("key", null, t);
    assertThat(s.service().chat(user("xin chào"), null).get("reply")).isEqualTo("Đã trả lời");
    assertThat(t.calls).hasSize(3);
    assertThat(t.calls.get(0).url()).contains("gemini-flash-lite-latest");
    assertThat(t.calls.get(2).url()).contains("gemini-3.1-flash-lite");
  }

  static LineQueue emptyLines() {
    LineQueue q = new LineQueue();
    q.push("{\"error\":{\"message\":\"overloaded\"}}");
    q.complete();
    return q;
  }
}
