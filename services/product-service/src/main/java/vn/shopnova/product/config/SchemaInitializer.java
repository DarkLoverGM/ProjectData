package vn.shopnova.product.config;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Phần schema Hibernate ddl-auto không tạo được: extension pg_trgm / unaccent, hàm f_unaccent, index
 * trigram tìm kiếm, GIN index cho specs, default cột và khóa ngoại NỘI BỘ product_db
 * ({@code stock_reservation_item → stock_reservation}). Không có FK sang bảng của service khác
 * (categoryId / brandId / shopId chỉ là UUID). Idempotent.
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
    List<String> statements =
        List.of(
            "CREATE EXTENSION IF NOT EXISTS pg_trgm",
            "CREATE EXTENSION IF NOT EXISTS unaccent",
            "CREATE OR REPLACE FUNCTION f_unaccent(text) RETURNS text"
                + " LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT"
                + " AS $$ SELECT public.unaccent('public.unaccent'::regdictionary, $1) $$",
            "CREATE INDEX IF NOT EXISTS idx_products_search_trgm ON products"
                + " USING gin (f_unaccent(lower(name || ' ' || sku)) gin_trgm_ops)",
            "CREATE INDEX IF NOT EXISTS idx_products_specs_gin ON products USING gin (specs jsonb_path_ops)",
            "ALTER TABLE products ALTER COLUMN specs SET DEFAULT '{}'::jsonb",
            "ALTER TABLE products ALTER COLUMN images SET DEFAULT '{}'",
            "DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_stock_reservation_item_reservation') THEN"
                + " ALTER TABLE stock_reservation_item ADD CONSTRAINT fk_stock_reservation_item_reservation"
                + " FOREIGN KEY (\"reservationId\") REFERENCES stock_reservation(id) ON DELETE CASCADE; END IF; END $$");
    for (String sql : statements) {
      try {
        jdbc.execute(sql);
      } catch (RuntimeException e) {
        log.error("Không thể chạy: {} — {}", sql.lines().findFirst().orElse(sql), e.getMessage());
      }
    }
    log.info("Đã sẵn sàng tìm kiếm sản phẩm (pg_trgm + unaccent) và khóa ngoại nội bộ product_db");
  }
}
