package vn.shopnova.review;

import java.util.regex.Pattern;

/** Bộ lọc từ khóa thô tục cơ bản (kiểm duyệt câu từ). */
public final class CommentModeration {
  private CommentModeration() {}

  /**
   * Như BANNED_WORDS_RE bên NestJS nhưng ranh giới từ hiểu Unicode: {@code \b} của JS chỉ coi
   * [A-Za-z0-9_] là chữ nên bỏ lọt các từ tiếng Việt bắt đầu bằng "đ"/"đụ"... đứng sau khoảng trắng.
   */
  private static final Pattern BANNED_WORDS =
      Pattern.compile(
          "(?<![\\p{L}\\p{N}_])(đụ|địt|lồn|cặc|đéo|vãi lồn|đồ chó|lừa đảo rác rưởi|fuck|shit)(?![\\p{L}\\p{N}_])",
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  public static boolean containsBannedWords(String content) {
    return content != null && BANNED_WORDS.matcher(content).find();
  }
}
