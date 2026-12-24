package vn.shopnova.assistant.chat;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import vn.shopnova.assistant.config.AssistantProperties;
import vn.shopnova.assistant.gemini.GeminiOverloadedException;
import vn.shopnova.assistant.gemini.GeminiStreamer;
import vn.shopnova.common.error.ApiException;

/**
 * Trợ lý Nova (port từ {@code assistant.service.ts}): vòng function calling với Gemini, stream chữ
 * ngay khi model sinh ra, tra cứu sẵn, request dự phòng (hedging), đổi model khi quá tải, thử lại,
 * cache câu hỏi chung 3 phút và giới hạn số cuộc chat đồng thời.
 */
public class AssistantService {

  private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

  /** Nhận sự kiện stream ({type: status|delta|reset|done, ...}). */
  @FunctionalInterface
  public interface EventSink {
    void send(Map<String, Object> event);
  }

  /** Các mốc thời gian (đổi được trong test). */
  public record Timings(long firstChunkMs, long hedgeFirstMs, long hedgeMs, long totalMs, long retryBaseMs) {
    /** Chưa có dữ liệu đầu tiên sau 10 s thì hủy; hedge sau 3 s (lượt đầu) / 3,5 s; tổng 30 s. */
    public static final Timings DEFAULT = new Timings(10_000, 3_000, 3_500, 30_000, 400);
  }

  static final int MAX_TOOL_ROUNDS = 6;
  static final long CACHE_TTL_MS = 3 * 60_000;
  static final int CACHE_MAX = 300;

  /** Trạng thái hiển thị cho người dùng khi đang chạy công cụ */
  static final Map<String, String> TOOL_STATUS =
      Map.ofEntries(
          Map.entry("search_products", "Đang tìm sản phẩm…"),
          Map.entry("get_product_detail", "Đang xem chi tiết sản phẩm…"),
          Map.entry("get_product_reviews", "Đang đọc đánh giá…"),
          Map.entry("list_categories_and_brands", "Đang xem danh mục…"),
          Map.entry("get_shop_info", "Đang kiểm tra shop…"),
          Map.entry("list_active_campaigns", "Đang xem sự kiện khuyến mãi…"),
          Map.entry("list_active_coupons", "Đang kiểm tra mã giảm giá…"),
          Map.entry("estimate_checkout", "Đang tính tiền…"),
          Map.entry("get_my_cart", "Đang xem giỏ hàng…"),
          Map.entry("get_my_orders", "Đang tra cứu đơn hàng…"),
          Map.entry("get_order_by_code", "Đang tra cứu đơn hàng…"),
          Map.entry("get_my_complaints", "Đang xem khiếu nại…"),
          Map.entry("propose_action", "Đang chuẩn bị thao tác…"));

  /** Công cụ đọc dữ liệu cá nhân -> không được cache câu trả lời */
  static final Set<String> PERSONAL_TOOLS =
      Set.of(
          "get_my_cart",
          "get_my_orders",
          "get_order_by_code",
          "get_my_complaints",
          "estimate_checkout",
          "list_active_coupons",
          "propose_action");

  private static final String ENGLISH_HINT =
      "\nIMPORTANT: The customer is writing in English. Reply entirely in English (translate product descriptions and policies yourself).";

  private static final DateTimeFormatter ISO_MILLIS =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

  private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

  private final AssistantProperties props;
  private final AssistantToolExecutor tools;
  private final GeminiStreamer gemini;
  private final ObjectMapper mapper;
  private final Prompts prompts;
  private final Timings timings;
  private final ReplyCache cache = new ReplyCache(CACHE_TTL_MS, CACHE_MAX, System::currentTimeMillis);
  /** Số cuộc chat đang gọi Gemini */
  private final AtomicInteger active = new AtomicInteger();

  public AssistantService(
      AssistantProperties props,
      AssistantToolExecutor tools,
      GeminiStreamer gemini,
      ObjectMapper mapper,
      Prompts prompts,
      Timings timings) {
    this.props = props;
    this.tools = tools;
    this.gemini = gemini;
    this.mapper = mapper;
    this.prompts = prompts;
    this.timings = timings;
  }

  // ------------------------------------------------------------------ public

  /** Bản không stream (giữ cho Postman / client cũ): {reply, products, actions}. */
  public Map<String, Object> chat(List<ChatMessage> messages, String userId) {
    Map<String, Object>[] fin = holder();
    chatStream(
        messages,
        userId,
        ev -> {
          if ("done".equals(ev.get("type"))) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("reply", ev.get("reply"));
            r.put("products", ev.get("products"));
            r.put("actions", ev.get("actions"));
            fin[0] = r;
          }
        });
    if (fin[0] == null) throw badGateway("Trợ lý AI không phản hồi, vui lòng thử lại");
    return fin[0];
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object>[] holder() {
    return (Map<String, Object>[]) new Map[1];
  }

  /** Bản stream: gửi lần lượt các sự kiện vào {@code sink}; lỗi được ném ra (ApiException). */
  public void chatStream(List<ChatMessage> messages, String userId, EventSink sink) {
    String apiKey = props.apiKey();
    if (apiKey == null) {
      throw ApiException.serviceUnavailable("Trợ lý AI chưa được cấu hình (thiếu GEMINI_API_KEY)");
    }
    // Model chính + các model dự phòng khi model chính quá tải (503/429/treo)
    List<String> models = props.models();

    ChatMessage last = messages.get(messages.size() - 1);
    if (!"user".equals(last.role())) {
      throw ApiException.badRequest("Tin nhắn cuối phải là của người dùng");
    }

    // Gemini yêu cầu hội thoại bắt đầu bằng lượt của user
    List<ChatMessage> history = new ArrayList<>(messages);
    while (!history.isEmpty() && !"user".equals(history.get(0).role())) history.remove(0);

    // Câu hỏi 1 lượt -> thử cache
    String cacheKey =
        history.size() == 1
            ? (userId != null ? "u" : "g") + ":" + WHITESPACE.matcher(ChatText.normalize(last.text())).replaceAll(" ").trim()
            : null;
    if (cacheKey != null) {
      ReplyCache.Reply hit = cache.get(cacheKey);
      if (hit != null) {
        sink.send(event("delta", "text", hit.reply()));
        sink.send(done(hit.reply(), hit.products(), hit.actions()));
        return;
      }
    }

    // Giới hạn tải: quá số cuộc chat đồng thời thì từ chối ngay thay vì xếp hàng,
    // tránh dồn request làm cạn quota Gemini của cả hệ thống
    int maxConcurrent = props.maxConcurrentOrDefault();
    for (; ; ) {
      int cur = active.get();
      if (cur >= maxConcurrent) {
        log.warn("Từ chối chat: đang xử lý {}/{}", cur, maxConcurrent);
        throw ApiException.serviceUnavailable("Trợ lý đang bận, bạn vui lòng thử lại sau ít giây");
      }
      if (active.compareAndSet(cur, cur + 1)) break;
    }
    try {
      run(apiKey, models, history, last, cacheKey, userId, sink);
    } finally {
      active.decrementAndGet();
    }
  }

  // --------------------------------------------------------------- internal

  private static Map<String, Object> event(String type, String key, Object value) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("type", type);
    m.put(key, value);
    return m;
  }

  private static Map<String, Object> done(
      String reply, List<ProductCard> products, List<Map<String, Object>> actions) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("type", "done");
    m.put("reply", reply);
    m.put("products", products);
    m.put("actions", actions);
    return m;
  }

  private static ApiException badGateway(String message) {
    return new ApiException(HttpStatus.BAD_GATEWAY, message);
  }

  private static RuntimeException toHttpError(RuntimeException err) {
    return err instanceof GeminiOverloadedException
        ? ApiException.serviceUnavailable("Trợ lý AI đang quá tải, vui lòng thử lại sau ít phút")
        : err;
  }

  private static boolean isText(JsonNode part) {
    JsonNode t = part.get("text");
    return t != null
        && t.isString()
        && !t.asString().isEmpty()
        && !part.path("thought").asBoolean(false)
        && !part.has("functionCall");
  }

  private void run(
      String apiKey,
      List<String> models,
      List<ChatMessage> history,
      ChatMessage last,
      String cacheKey,
      String userId,
      EventSink sink) {
    int modelIndex = 0;
    ArrayNode contents = mapper.createArrayNode();
    for (ChatMessage m : history) {
      ObjectNode c = contents.addObject();
      c.put("role", m.role());
      c.putArray("parts").addObject().put("text", m.text());
    }

    ToolContext ctx = new ToolContext(userId);
    String languageHint = ChatText.looksEnglish(last.text()) ? ENGLISH_HINT : "";
    String systemText =
        prompts.systemPrompt()
            + "\n\nNgười dùng hiện tại: "
            + (userId != null ? "đã đăng nhập" : "chưa đăng nhập")
            + ". Thời gian hiện tại: "
            + ISO_MILLIS.format(Instant.now())
            + "."
            + languageHint;

    StringBuilder reply = new StringBuilder();
    boolean usedPersonalTool = false;

    // Tra cứu sẵn -> thường chỉ cần 1 lượt gọi Gemini
    String prefetchText = "";
    try {
      JsonNode pre = tools.prefetch(last.text(), ctx, history.subList(0, history.size() - 1));
      if (pre != null && !pre.isNull() && !pre.has("query")) {
        // Câu hỏi so sánh trong các mẫu vừa gợi ý
        prefetchText =
            "\n\n## Ngữ cảnh cho tin nhắn hiện tại\n"
                + pre.path("context").asString("")
                + "\n"
                + mapper.writeValueAsString(pre.get("previouslySuggested"));
      } else if (pre != null && !pre.isNull()) {
        prefetchText =
            "\n\n## Kết quả tra cứu sẵn cho tin nhắn hiện tại\nHệ thống đã tự chạy search_products("
                + mapper.writeValueAsString(pre.get("query"))
                + "). Nếu kết quả phù hợp và ĐỦ cho mọi loại sản phẩm khách hỏi thì TRẢ LỜI NGAY, không gọi lại. Nếu còn thiếu loại nào (VD khách hỏi combo nhiều món), không liên quan, hoặc cần tính tiền/mã giảm giá/đơn hàng thì gọi công cụ như bình thường.\n"
                + mapper.writeValueAsString(pre);
      }
    } catch (RuntimeException err) {
      log.warn("Prefetch lỗi: {}", err.getMessage());
    }
    String fullSystemText = systemText + prefetchText;

    for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
      ObjectNode body = mapper.createObjectNode();
      body.putObject("systemInstruction").putArray("parts").addObject().put("text", fullSystemText);
      body.set("contents", contents);
      body.putArray("tools").addObject().set("functionDeclarations", prompts.functionDeclarations());
      // Vòng cuối: tắt function calling để buộc model trả lời bằng văn bản
      body.putObject("toolConfig")
          .putObject("functionCallingConfig")
          .put("mode", round == MAX_TOOL_ROUNDS ? "NONE" : "AUTO");
      body.putObject("generationConfig").put("temperature", 0.4).put("maxOutputTokens", 1500);
      byte[] bytes = mapper.writeValueAsBytes(body);

      if (!reply.isEmpty() && reply.charAt(reply.length() - 1) != '\n') {
        reply.append("\n\n");
        sink.send(event("delta", "text", "\n\n"));
      }

      // Thử: model hiện tại (2 lần) -> model dự phòng (chỉ ở lượt đầu, vì thoughtSignature của
      // lượt trước gắn với model đã sinh ra nó)
      List<ObjectNode> parts = null;
      for (int attempt = 0; parts == null; attempt++) {
        String model = models.get(modelIndex);
        // Request dự phòng: lượt đầu dùng model kế tiếp (còn "rảnh"), các lượt sau phải giữ cùng model
        String hedgeModel = round == 0 && modelIndex < models.size() - 1 ? models.get(modelIndex + 1) : model;
        GeminiStreamer.Winner winner = new GeminiStreamer.Winner(model);
        long startedAt = System.currentTimeMillis();
        boolean[] emitted = {false};
        int replyBefore = reply.length();
        try {
          List<ObjectNode> collectedParts = new ArrayList<>();
          // Lúc đông (quá nửa sức chứa) thì không bắn request song song để khỏi nhân đôi tải
          boolean busy = active.get() > props.maxConcurrentOrDefault() / 2.0;
          long hedgeMs = busy ? -1 : round == 0 ? timings.hedgeFirstMs() : timings.hedgeMs();
          gemini.hedgedStream(
              apiKey,
              model,
              hedgeModel,
              bytes,
              hedgeMs,
              winner,
              part -> {
                collectedParts.add(part);
                if (isText(part)) {
                  emitted[0] = true;
                  String text = part.get("text").asString();
                  reply.append(text);
                  sink.send(event("delta", "text", text));
                }
              });
          log.debug("[timing] round {} {} {}ms", round, winner.model, System.currentTimeMillis() - startedAt);
          if (!winner.model.equals(model)) modelIndex = models.indexOf(winner.model);
          parts = collectedParts;
        } catch (GeminiOverloadedException err) {
          if (emitted[0]) {
            // Đã hiện một phần chữ rồi bị ngắt -> xóa phần dở dang trước khi thử lại
            reply.setLength(replyBefore);
            sink.send(event("reset", "text", reply.toString()));
          }
          log.warn(
              "Gemini {} lỗi/treo (lần {}, {}ms)", model, attempt + 1, System.currentTimeMillis() - startedAt);
          if (round == 0 && attempt >= 1 && modelIndex < models.size() - 1) {
            modelIndex++;
            log.warn("Chuyển sang model {}", models.get(modelIndex));
          } else if (attempt >= 2) {
            throw toHttpError(err);
          } else {
            sleep(timings.retryBaseMs() * (attempt + 1));
          }
        }
      }

      List<ObjectNode> calls = parts.stream().filter(p -> p.has("functionCall")).toList();
      if (calls.isEmpty()) {
        String text = reply.toString().strip();
        boolean empty = text.isEmpty();
        if (empty) {
          text = "Xin lỗi, mình chưa hiểu ý bạn. Bạn có thể nói rõ hơn được không?";
          sink.send(event("delta", "text", text));
        }
        List<Map<String, Object>> actions = ctx.actions();
        List<String> forced = new ArrayList<>();
        // Sản phẩm trong nút thao tác luôn hiện thẻ
        for (Map<String, Object> a : actions) {
          if ("add_to_cart".equals(a.get("type")) && a.get("product") instanceof ProductCard pc) forced.add(pc.id());
        }
        List<ProductCard> products = ChatText.pickMentionedProducts(text, ctx.collected(), forced);
        if (cacheKey != null && !usedPersonalTool && !empty) {
          cache.put(cacheKey, new ReplyCache.Reply(text, products, actions));
        }
        sink.send(done(text, products, actions));
        return;
      }

      // Giữ nguyên nội dung model (kể cả thoughtSignature) để gửi lại
      ObjectNode modelTurn = contents.addObject();
      modelTurn.put("role", "model");
      ArrayNode modelParts = modelTurn.putArray("parts");
      parts.forEach(modelParts::add);

      Set<String> statuses = new LinkedHashSet<>();
      for (ObjectNode c : calls) {
        statuses.add(TOOL_STATUS.getOrDefault(c.path("functionCall").path("name").asString(""), "Đang tra cứu…"));
      }
      sink.send(event("status", "text", String.join(" ", statuses)));

      for (ObjectNode c : calls) {
        if (PERSONAL_TOOLS.contains(c.path("functionCall").path("name").asString(""))) usedPersonalTool = true;
      }
      // Các công cụ trong cùng 1 lượt chạy song song
      List<ObjectNode> responses = runTools(calls, ctx, models.get(modelIndex));
      ObjectNode userTurn = contents.addObject();
      userTurn.put("role", "user");
      ArrayNode respParts = userTurn.putArray("parts");
      responses.forEach(respParts::add);
    }

    throw badGateway("Trợ lý AI không phản hồi, vui lòng thử lại");
  }

  private List<ObjectNode> runTools(List<ObjectNode> calls, ToolContext ctx, String model) {
    try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Future<ObjectNode>> futures = new ArrayList<>();
      for (ObjectNode part : calls) {
        JsonNode fc = part.get("functionCall");
        String name = fc.path("name").asString("");
        JsonNode rawArgs = fc.get("args");
        ObjectNode args = rawArgs instanceof ObjectNode o ? o : mapper.createObjectNode();
        futures.add(
            exec.submit(
                () -> {
                  log.debug("[{}] tool {} {}", model, name, args);
                  Object result;
                  try {
                    result = tools.execute(name, args, ctx);
                  } catch (RuntimeException err) {
                    log.warn("Tool {} failed: {}", name, err.getMessage());
                    result = Map.of("error", "INTERNAL_ERROR");
                  }
                  ObjectNode resp = mapper.createObjectNode();
                  ObjectNode fr = resp.putObject("functionResponse");
                  fr.put("name", name);
                  fr.putObject("response").set("result", mapper.valueToTree(result));
                  return resp;
                }));
      }
      List<ObjectNode> out = new ArrayList<>();
      for (Future<ObjectNode> f : futures) {
        try {
          out.add(f.get());
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw ApiException.serviceUnavailable("Yêu cầu bị gián đoạn, vui lòng thử lại sau.");
        } catch (java.util.concurrent.ExecutionException e) {
          throw new IllegalStateException(e.getCause());
        }
      }
      return out;
    }
  }

  private static void sleep(long ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw ApiException.serviceUnavailable("Yêu cầu bị gián đoạn, vui lòng thử lại sau.");
    }
  }
}
