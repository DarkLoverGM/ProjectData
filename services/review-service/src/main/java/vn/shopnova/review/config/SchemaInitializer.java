package vn.shopnova.review.config;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Phần schema review_db mà Hibernate ddl-auto không tạo: default {@code images = '{}'} và khóa ngoại NỘI BỘ
 * comment.parentId → comment (ON DELETE CASCADE, xóa hẳn bình luận cha thì xóa luôn trả lời). productId /
 * userId trỏ sang product-service / auth-service nên không có khóa ngoại. Idempotent.
 */
@Component
@Order(1)
public class SchemaInitializer implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

  private final JdbcTemplate jdbc;

  public SchemaInitializer(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void run(ApplicationArguments args) {
    for (String sql :
        List.of(
            "ALTER TABLE comment ALTER COLUMN images SET DEFAULT '{}'",
            "DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_comment_parent') THEN"
                + " ALTER TABLE comment ADD CONSTRAINT fk_comment_parent"
                + " FOREIGN KEY (\"parentId\") REFERENCES comment(id) ON DELETE CASCADE; END IF; END $$")) {
      try {
        jdbc.execute(sql);
      } catch (RuntimeException e) {
        log.error("Không thể chạy: {} — {}", sql, e.getMessage());
      }
    }
  }
}
