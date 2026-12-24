package vn.shopnova.assistant.chat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hàm thuần về văn bản của trợ lý (normalize, pickMentionedProducts, looksEnglish). */
public final class ChatText {

  private ChatText() {}

  private static final Pattern COMBINING = Pattern.compile("[\\u0300-\\u036f]");
  private static final Pattern D_STROKE = Pattern.compile("đ", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  /** Bỏ dấu tiếng Việt + về chữ thường để so khớp tên sản phẩm */
  public static String normalize(String text) {
    String s = Normalizer.normalize(text, Normalizer.Form.NFD);
    s = COMBINING.matcher(s).replaceAll("");
    s = D_STROKE.matcher(s).replaceAll("d");
    return s.toLowerCase(Locale.ROOT);
  }

  private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
  private static final Pattern DIGIT = Pattern.compile("\\d");
  private static final Pattern GENERIC_SPEC = Pattern.compile("^\\d+(gb|tb|mah|mm|hz|w|inch|mp)$");
  private static final Pattern NETWORK = Pattern.compile("^[345]g$");

  /**
   * Chỉ hiển thị thẻ cho sản phẩm thực sự được nhắc tới trong câu trả lời (model thường tra cứu
   * nhiều hơn những gì nó gợi ý).
   */
  public static List<ProductCard> pickMentionedProducts(
      String reply, List<ProductCard> products, List<String> alwaysInclude) {
    String text = normalize(reply);
    Set<String> forced = new HashSet<>(alwaysInclude);
    record Scored(ProductCard p, double score) {}
    List<Scored> scored = new ArrayList<>();
    for (ProductCard p : products) {
      List<String> tokens = new ArrayList<>();
      for (String t : NON_ALNUM.split(normalize(p.name() == null ? "" : p.name()))) {
        if (t.length() >= 2) tokens.add(t);
      }
      long hits = tokens.stream().filter(text::contains).count();
      // Mã model (có chữ số, VD "1000xm5", "s25") đủ để nhận diện khi model gọi tên rút gọn
      // Bỏ thông số chung (16gb, 512gb, 5g, 6000mah...) vì nhiều sản phẩm cùng có
      List<String> modelTokens =
          tokens.stream()
              .filter(
                  t ->
                      DIGIT.matcher(t).find()
                          && t.length() >= 3
                          && !GENERIC_SPEC.matcher(t).matches()
                          && !NETWORK.matcher(t).matches())
              .toList();
      boolean modelHit = !modelTokens.isEmpty() && modelTokens.stream().allMatch(text::contains);
      double score = tokens.isEmpty() ? 0 : (double) hits / tokens.size();
      if (forced.contains(p.id())) scored.add(new Scored(p, 2));
      else scored.add(new Scored(p, modelHit ? Math.max(score, 0.6) : score));
    }
    return scored.stream()
        .filter(s -> s.score() >= 0.6)
        .sorted(Comparator.comparingDouble(Scored::score).reversed())
        .limit(6)
        .map(Scored::p)
        .toList();
  }

  private static final Pattern VIETNAMESE =
      Pattern.compile(
          "[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]",
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  private static final Pattern EN_WORD = Pattern.compile("[a-z']+");
  private static final Set<String> COMMON =
      Set.of(
          "the", "a", "an", "is", "are", "what", "which", "how", "do", "does", "can", "i", "you", "my", "your",
          "for", "to", "of", "and", "or", "with", "want", "need", "buy", "price", "cheapest", "best", "order",
          "have", "sell", "any", "there", "please", "hello", "hi", "thanks", "where", "when", "why", "me");

  /** Ước lượng tin nhắn viết bằng tiếng Anh (không dấu tiếng Việt + có từ tiếng Anh phổ biến) */
  public static boolean looksEnglish(String text) {
    if (VIETNAMESE.matcher(text).find()) return false;
    Matcher m = EN_WORD.matcher(text.toLowerCase(Locale.ROOT));
    int words = 0;
    int hits = 0;
    while (m.find()) {
      words++;
      if (COMMON.contains(m.group())) hits++;
    }
    return words >= 2 && (double) hits / words >= 0.25;
  }

  /** Như Number.toLocaleString('vi-VN'): 1234567.5 → "1.234.567,5". */
  public static String formatVnd(double amount) {
    java.text.DecimalFormatSymbols sym = new java.text.DecimalFormatSymbols(Locale.ROOT);
    sym.setGroupingSeparator('.');
    sym.setDecimalSeparator(',');
    java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.###", sym);
    f.setRoundingMode(java.math.RoundingMode.HALF_EVEN);
    return f.format(amount);
  }

  /** Số kiểu JS cho JSON: 300000 (không phải 300000.0). */
  public static Number num(double v) {
    if (v == Math.rint(v) && !Double.isInfinite(v) && Math.abs(v) < 1e15) return (long) v;
    return v;
  }
}
