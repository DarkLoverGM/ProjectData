package vn.shopnova.assistant.catalog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phân tích câu hỏi tự nhiên cho trợ lý AI (port từ {@code assistant.tools.ts} bên NestJS): tách từ
 * khóa, khoảng giá, ý sắp xếp, loại sản phẩm và đoán chủ đề của câu hỏi tiếp nối. Hàm thuần, không
 * truy cập DB (trừ {@link #conversationTopic} nhận hàm tra danh mục từ ngoài vào).
 */
public final class AssistantText {

  private AssistantText() {}

  private static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

  /** Từ không mang nghĩa tìm kiếm trong câu hỏi tự nhiên */
  static final Set<String> STOP_WORDS =
      new HashSet<>(
          Arrays.asList(
              ("cho của và với các những nào gì là có không được nên muốn cần tìm mua giúp mình tôi em anh chị bạn shop "
                      + "loại cái con chiếc dòng mẫu hàng sản phẩm tốt nhất rẻ đắt giá tầm khoảng dưới trên từ đến triệu nghìn k "
                      + "hợp phù để dùng đang hiện ra sao thế nào nhé ạ ơi the a an for with under best cheap good any "
                      + "what which is are do does you your i me my we have has sell sold buy want need how can there show recommend please some me "
                      // từ chung chung về cấu hình: "thiết bị có chip i9" -> chỉ giữ "i9"
                      + "thiết bị chip vi xử lý cpu device devices chipset processor with")
                  .split(" ")));

  private static final Pattern HAS_LETTER = Pattern.compile("[a-zA-Z]");
  private static final Pattern HAS_DIGIT = Pattern.compile("\\d");

  /**
   * Mã thông số / mã model (vừa có chữ vừa có số: i9, i7, m3, s25, 1000xm5, rtx4060, 16gb...). Đây là
   * thứ khách hỏi đích danh nên BẮT BUỘC phải khớp, không được tính "khớp một nửa".
   */
  public static boolean isSpecCode(String word) {
    return HAS_LETTER.matcher(word).find() && HAS_DIGIT.matcher(word).find() && word.length() >= 2;
  }

  /**
   * Regex PostgreSQL cho 1 từ khóa: phải bắt đầu ở đầu một từ (tránh "ho" khớp "iphone"); từ ngắn (≤3
   * ký tự) phải khớp nguyên từ, từ dài cho phép khớp tiền tố ("airpod" -> "airpods").
   */
  public static String wordPattern(String word) {
    String escaped = word.replaceAll("[.*+?^${}()|\\[\\]\\\\]", "\\\\$0");
    String sep = "[[:space:][:punct:]]";
    return "(^|" + sep + ")" + escaped + (word.length() <= 3 ? "($|" + sep + ")" : "");
  }

  private static final String JAVA_SEP = "[\\s\\p{Punct}\\p{P}\\p{S}]";
  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern NON_ASCII = Pattern.compile("[\\u0080-\\uffff]");

  /**
   * Bản Java của {@link #wordPattern} để dò tên danh mục / thương hiệu / shop (dữ liệu của service khác,
   * không JOIN được trong SQL của product-service).
   */
  public static Pattern javaWordPattern(String word) {
    return Pattern.compile(
        "(^|" + JAVA_SEP + ")" + Pattern.quote(word) + (word.length() <= 3 ? "($|" + JAVA_SEP + ")" : ""));
  }

  /** Từ có dấu / ký tự ngoài ASCII → so khớp đúng dấu; ngược lại bỏ dấu cả hai bên. */
  public static boolean isAccented(String word) {
    return NON_ASCII.matcher(word).find();
  }

  /** Bỏ dấu tiếng Việt như {@code unaccent()} của PostgreSQL ("Điện thoại" → "Dien thoai"). */
  public static String unaccent(String s) {
    String n = MARKS.matcher(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)).replaceAll("");
    return n.replace('đ', 'd').replace('Đ', 'D');
  }

  /** Tên (danh mục, thương hiệu, shop) có khớp từ khóa không — cùng ngữ nghĩa với điều kiện SQL ở product-service. */
  public static boolean nameMatches(String name, String word, Pattern javaPattern) {
    if (name == null) return false;
    String l = lower(name);
    return javaPattern.matcher(isAccented(word) ? l : unaccent(l)).find();
  }

  /** Khoảng giá tách từ câu hỏi; {@code rest} = phần câu còn lại sau khi bỏ cụm giá. */
  public record PriceRange(Long minPrice, Long maxPrice, String rest) {}

  private static final String NUM = "(\\d+(?:[.,]\\d+)?)";
  private static final String UNIT = "(triệu|trieu|tr|m|million|k|nghìn|ngàn|nghin|ngan)";
  private static final Pattern THOUSAND_UNIT = Pattern.compile("^(k|nghìn|ngàn|nghin|ngan)$", CI);
  private static final Pattern RANGE =
      Pattern.compile(
          "(?:từ|tu|from)?\\s*" + NUM + "\\s*" + UNIT + "?\\s*(?:-|đến|den|tới|toi|to)\\s*" + NUM + "\\s*" + UNIT,
          CI);
  private static final Pattern BELOW =
      Pattern.compile(
          "(?:dưới|duoi|không quá|khong qua|tối đa|toi da|max|under|below|<)\\s*" + NUM + "\\s*" + UNIT, CI);
  private static final Pattern ABOVE =
      Pattern.compile("(?:trên|tren|hơn|hon|ít nhất|it nhat|over|above|>)\\s*" + NUM + "\\s*" + UNIT, CI);
  private static final Pattern AROUND =
      Pattern.compile("(?:tầm|tam|khoảng|khoang|around|about|~)\\s*" + NUM + "\\s*" + UNIT, CI);
  private static final Pattern BUDGET =
      Pattern.compile("(?:có|co|ngân sách|ngan sach|budget)\\s*" + NUM + "\\s*" + UNIT, CI);

  private static long toNumber(String n, String unit) {
    long mult = unit != null && THOUSAND_UNIT.matcher(unit).matches() ? 1_000 : 1_000_000;
    return Math.round(Double.parseDouble(n.replaceFirst(",", ".")) * mult);
  }

  private static String cut(String text, Matcher m) {
    return text.substring(0, m.start()) + " " + text.substring(m.end());
  }

  /** Tách khoảng giá từ câu hỏi tự nhiên ("dưới 5 triệu", "tầm 20tr", "từ 2 đến 4 triệu", "under 1 million") */
  public static PriceRange parsePriceRange(String text) {
    String rest = text;
    Long minPrice = null;
    Long maxPrice = null;
    Matcher m = RANGE.matcher(rest);
    if (m.find()) {
      minPrice = toNumber(m.group(1), m.group(2) != null ? m.group(2) : m.group(4));
      maxPrice = toNumber(m.group(3), m.group(4));
      rest = cut(rest, m);
    } else {
      m = BELOW.matcher(rest);
      boolean found = m.find();
      if (!found) {
        m = BUDGET.matcher(rest);
        found = m.find();
      }
      if (found) {
        maxPrice = toNumber(m.group(1), m.group(2));
        rest = cut(rest, m);
      }
      m = ABOVE.matcher(rest);
      if (m.find()) {
        minPrice = toNumber(m.group(1), m.group(2));
        rest = cut(rest, m);
      }
      if (minPrice == null && maxPrice == null) {
        m = AROUND.matcher(rest);
        if (m.find()) {
          long v = toNumber(m.group(1), m.group(2));
          minPrice = Math.round(v * 0.8);
          maxPrice = Math.round(v * 1.15);
          rest = cut(rest, m);
        }
      }
    }
    return new PriceRange(minPrice, maxPrice, rest);
  }

  public record SortHint(String sort, String rest) {}

  /** Nhận biết ý sắp xếp trong câu hỏi ("rẻ nhất", "giảm sâu nhất", "cheapest"...) và bỏ cụm đó khỏi từ khóa */
  private static final List<Map.Entry<Pattern, String>> SORT_HINTS =
      List.of(
          Map.entry(
              Pattern.compile(
                  "(rẻ nhất|re nhat|giá thấp nhất|gia thap nhat|giá rẻ nhất|cheapest|lowest price)", CI),
              "price_asc"),
          Map.entry(
              Pattern.compile("(đắt nhất|dat nhat|giá cao nhất|gia cao nhat|cao cấp nhất|most expensive)", CI),
              "price_desc"),
          Map.entry(
              Pattern.compile(
                  "(giảm giá sâu|giam gia sau|giảm sâu|giam sau|giảm nhiều|giam nhieu|đang sale|dang sale|khuyến mãi sâu|biggest discount|on sale)",
                  CI),
              "discount"),
          Map.entry(
              Pattern.compile("(bán chạy|ban chay|phổ biến|pho bien|hot nhất|hot nhat|best ?sell)", CI),
              "best_selling"),
          Map.entry(
              Pattern.compile("(đánh giá cao|danh gia cao|nhiều sao|nhieu sao|top rated|highest rated)", CI),
              "rating"),
          Map.entry(Pattern.compile("(mới nhất|moi nhat|mới ra|moi ra|newest|latest)", CI), "newest"));

  public static SortHint parseSortHint(String text) {
    for (Map.Entry<Pattern, String> e : SORT_HINTS) {
      Matcher m = e.getKey().matcher(text);
      if (m.find()) return new SortHint(e.getValue(), cut(text, m));
    }
    return new SortHint(null, text);
  }

  /** Các loại sản phẩm để tách câu hỏi kiểu combo ("chuột, bàn phím và đồng hồ") */
  static final List<String> PRODUCT_NOUNS =
      List.of(
          "điện thoại", "laptop", "máy tính bảng", "ipad", "tai nghe", "loa", "đồng hồ", "chuột", "bàn phím",
          "màn hình", "máy ảnh", "flycam", "camera", "sạc dự phòng", "pin dự phòng", "củ sạc", "cáp", "ổ cứng",
          "thẻ nhớ", "webcam", "hub");

  private static final Map<String, Pattern> NOUN_PATTERNS = new LinkedHashMap<>();
  private static final Map<String, Pattern> FEATURE_PATTERNS = new LinkedHashMap<>();

  static {
    for (String n : PRODUCT_NOUNS) {
      NOUN_PATTERNS.put(
          n, Pattern.compile("(^|[\\s,.;:!?/()-])" + Pattern.quote(n) + "($|[\\s,.;:!?/()-])"));
      FEATURE_PATTERNS.put(
          n,
          Pattern.compile(
              "(có|với|kèm|dùng|trang bị|tích hợp|hỗ trợ)\\s+" + Pattern.quote(n) + "(?!\\s+(nào|gì))"));
    }
  }

  private static String lower(String s) {
    return s.toLowerCase(Locale.ROOT);
  }

  public static List<String> productNouns(String text) {
    String l = lower(text);
    List<String> out = new ArrayList<>();
    for (String n : PRODUCT_NOUNS) if (NOUN_PATTERNS.get(n).matcher(l).find()) out.add(n);
    return out;
  }

  /** Loại sản phẩm đứng sau "có/với/kèm…" là thuộc tính ("con nào có màn hình full hd"), trừ khi theo sau là "nào/gì" */
  static boolean isFeatureUsage(String text, String noun) {
    Pattern p = FEATURE_PATTERNS.get(noun);
    if (p == null) {
      p = Pattern.compile("(có|với|kèm|dùng|trang bị|tích hợp|hỗ trợ)\\s+" + Pattern.quote(noun) + "(?!\\s+(nào|gì))");
    }
    return p.matcher(lower(text)).find();
  }

  /** Dấu hiệu câu hỏi tiếp nối, nói trống không về loại sản phẩm đang bàn */
  static final Pattern FOLLOW_UP_RE =
      Pattern.compile(
          "(^|[\\s,.;!?])(con|cái|mẫu|loại|chiếc|máy|bản|nó|chúng|nào|còn|thì sao|which|ones?|them|it)($|[\\s,.;!?])",
          CI);

  /** Hỏi so sánh trong các mẫu vừa gợi ý: "con nào nhẹ nhất", "cái nào tốt hơn", "nên chọn con nào" */
  static final Pattern COMPARE_RE =
      Pattern.compile("(nhất|hơn|so sánh|khác nhau|nên chọn|nên lấy|nên mua|best|most|better|-est\\b)", CI);

  /** Cụm tên chip có số đứng riêng: "8 gen 3", "7+ gen 3", "8 elite" -> giữ nguyên cả cụm */
  private static final Pattern CHIP_PHRASE_RE =
      Pattern.compile("\\b\\d+\\+?\\s*gen\\s*\\d+\\b|\\b\\d+\\s+elite\\b", CI);

  private static final Pattern SPLIT = Pattern.compile("[\\s,.;!?()/]+");
  private static final Pattern SINGLE_DIGIT = Pattern.compile("^\\d$");

  public static List<String> keywordTerms(String keyword) {
    String l = lower(keyword);
    Set<String> out = new LinkedHashSet<>();
    Matcher m = CHIP_PHRASE_RE.matcher(l);
    while (m.find()) {
      out.add(
          m.group()
              .replaceAll("\\s+", " ")
              .replaceFirst("(\\d)gen", "$1 gen")
              .replaceFirst("gen(\\d)", "gen $1"));
    }
    String rest = CHIP_PHRASE_RE.matcher(l).replaceAll(" ");
    for (String w : SPLIT.split(rest)) {
      // bỏ số 1 chữ số (thường là giá "5 triệu"), giữ "27" (inch), "30w"...
      if (!w.isEmpty() && !STOP_WORDS.contains(w) && !SINGLE_DIGIT.matcher(w).matches()) out.add(w);
    }
    return out.stream().limit(8).toList();
  }

  /** Một lượt hội thoại trước đó (để đoán loại sản phẩm đang bàn) */
  public record Turn(String role, String text, List<UUID> productIds) {
    boolean hasProducts() {
      return productIds != null && !productIds.isEmpty();
    }
  }

  /** Danh mục của một sản phẩm (null nếu sản phẩm không có danh mục). */
  public record ProductCategory(UUID productId, UUID categoryId, String categoryName) {}

  /** Chủ đề đang bàn: loại sản phẩm (noun) hoặc danh mục của các sản phẩm vừa gợi ý. */
  public record Topic(String noun, UUID categoryId, String label) {}

  /**
   * Đoán loại sản phẩm đang bàn khi câu hiện tại không nêu rõ: lấy từ tin gần nhất của khách có nêu
   * loại sản phẩm, hoặc danh mục của các sản phẩm trợ lý vừa gợi ý.
   */
  public static Topic conversationTopic(
      String text,
      List<String> nouns,
      List<Turn> history,
      Function<List<UUID>, List<ProductCategory>> categoriesOf) {
    if (history.isEmpty()) return null;
    List<String> featureNouns = nouns.stream().filter(n -> isFeatureUsage(text, n)).toList();
    // Khách nêu đích danh loại sản phẩm -> không cần ngữ cảnh
    if (nouns.size() > featureNouns.size()) return null;
    if (featureNouns.isEmpty() && !FOLLOW_UP_RE.matcher(text).find()) return null;

    for (int i = history.size() - 1; i >= 0; i--) {
      Turn turn = history.get(i);
      if ("user".equals(turn.role())) {
        String t = turn.text() == null ? "" : turn.text();
        for (String n : productNouns(t)) {
          if (!isFeatureUsage(t, n)) return new Topic(n, null, n);
        }
      } else if (turn.hasProducts()) {
        List<UUID> ids = turn.productIds().stream().limit(10).toList();
        Map<UUID, int[]> counts = new LinkedHashMap<>();
        Map<UUID, String> names = new LinkedHashMap<>();
        for (ProductCategory r : categoriesOf.apply(ids)) {
          if (r.categoryId() == null) continue;
          counts.computeIfAbsent(r.categoryId(), k -> new int[1])[0]++;
          names.putIfAbsent(r.categoryId(), r.categoryName());
        }
        UUID top = null;
        int best = 0;
        for (Map.Entry<UUID, int[]> e : counts.entrySet()) {
          if (e.getValue()[0] > best) {
            best = e.getValue()[0];
            top = e.getKey();
          }
        }
        if (top != null) return new Topic(null, top, names.get(top));
      }
    }
    return null;
  }
}
