package vn.shopnova.campaign;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import vn.shopnova.common.error.ApiException;

class CampaignServiceTest {

  @Test
  void parsesIsoDatesLikeJsDate() {
    assertThat(CampaignService.parseDate("2026-01-02", "startDate")).isEqualTo(Instant.parse("2026-01-02T00:00:00Z"));
    assertThat(CampaignService.parseDate("2026-01-02T10:00:00+07:00", "startDate"))
        .isEqualTo(Instant.parse("2026-01-02T03:00:00Z"));
    assertThat(CampaignService.parseDate("2026-01-02T10:00:00", "endDate")).isEqualTo(Instant.parse("2026-01-02T10:00:00Z"));
    assertThatThrownBy(() -> CampaignService.parseDate("hôm nay", "endDate"))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("endDate must be a valid ISO 8601 date string");
  }

  @Test
  void minDiscountAndVndFormat() {
    double max = CampaignService.maxAllowedPrice(new BigDecimal("1000000.00"), 10);
    assertThat(max).isEqualTo(900000.0);
    assertThat(CampaignService.formatVnd(Math.floor(max))).isEqualTo("900.000");
    assertThat(CampaignService.formatVnd(1234567)).isEqualTo("1.234.567");
  }

  @Test
  void updateRejectsEndBeforeStart() {
    Instant start = Instant.parse("2026-06-10T00:00:00Z");
    CampaignService.validateWindow(start, start);
    assertThatThrownBy(() -> CampaignService.validateWindow(start, start.minusSeconds(1)))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("endDate must not be before startDate");
  }

  @Test
  void runningWindowIsInclusive() {
    Campaign c = new Campaign();
    Instant now = Instant.parse("2026-06-01T00:00:00Z");
    c.startDate = now;
    c.endDate = now;
    assertThat(CampaignService.isRunning(c, now)).isTrue();
    assertThat(CampaignService.isRunning(c, now.plusSeconds(1))).isFalse();
    assertThat(CampaignService.isRunning(c, now.minusSeconds(1))).isFalse();
  }
}
