package vn.shopnova.category.config;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Phần schema Hibernate ddl-auto không tạo: default cột jsonb và khóa ngoại nội bộ
 * {@code category.parentId → category.id ON DELETE SET NULL} (cùng database nên được phép). Idempotent.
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
            "ALTER TABLE category ALTER COLUMN \"specFields\" SET DEFAULT '[]'::jsonb",
            "DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_category_parent') THEN"
                + " ALTER TABLE category ADD CONSTRAINT fk_category_parent FOREIGN KEY (\"parentId\")"
                + " REFERENCES category(id) ON DELETE SET NULL; END IF; END $$")) {
      try {
        jdbc.execute(sql);
      } catch (RuntimeException e) {
        log.error("Không thể chạy: {} — {}", sql, e.getMessage());
      }
    }
  }
}
