package vn.shopnova.campaign.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Khóa ngoại NỘI BỘ campaign_db mà Hibernate ddl-auto không tạo: campaign_product.campaignId → campaign
 * (ON DELETE CASCADE, xóa vĩnh viễn sự kiện thì xóa luôn đăng ký). productId / shopId trỏ sang service
 * khác nên không có khóa ngoại. Idempotent.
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
    try {
      jdbc.execute(
          "DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_campaign_product_campaign') THEN"
              + " ALTER TABLE campaign_product ADD CONSTRAINT fk_campaign_product_campaign"
              + " FOREIGN KEY (\"campaignId\") REFERENCES campaign(id) ON DELETE CASCADE; END IF; END $$");
    } catch (RuntimeException e) {
      log.error("Không tạo được khóa ngoại campaign_product → campaign: {}", e.getMessage());
    }
  }
}
