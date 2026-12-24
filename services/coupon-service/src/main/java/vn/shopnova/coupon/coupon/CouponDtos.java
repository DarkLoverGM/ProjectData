package vn.shopnova.coupon.coupon;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import vn.shopnova.common.error.ApiException;

public final class CouponDtos {
  private CouponDtos() {}

  static final String DISCOUNT_TYPE_MSG = "must be one of the following values: percent, fixed";

  /**
   * Field chung của Create/Update. Setter ghi lại field nào client có gửi (kể cả null) để PATCH
   * giống TypeORM update({...dto}): field không gửi thì giữ nguyên, gửi null thì xóa giá trị.
   */
  public static class CouponFields {
    protected final Set<String> present = new HashSet<>();

    @Size(min = 2, max = 50)
    protected String code;

    @Size(max = 255)
    protected String description;

    @Pattern(regexp = "percent|fixed", message = DISCOUNT_TYPE_MSG)
    protected String discountType;

    @DecimalMin("0")
    protected BigDecimal discountValue;

    @DecimalMin("0")
    protected BigDecimal minOrderAmount;

    @DecimalMin("0")
    protected BigDecimal maxDiscountAmount;

    @Min(1)
    protected Integer usageLimit;

    protected String startDate;
    protected String endDate;
    protected Boolean isActive;

    public boolean has(String field) { return present.contains(field); }

    public String getCode() { return code; }
    public void setCode(String v) { code = v; present.add("code"); }
    public String getDescription() { return description; }
    public void setDescription(String v) { description = v; present.add("description"); }
    public String getDiscountType() { return discountType; }
    public void setDiscountType(String v) { discountType = v; present.add("discountType"); }
    public BigDecimal getDiscountValue() { return discountValue; }
    public void setDiscountValue(BigDecimal v) { discountValue = v; present.add("discountValue"); }
    public BigDecimal getMinOrderAmount() { return minOrderAmount; }
    public void setMinOrderAmount(BigDecimal v) { minOrderAmount = v; present.add("minOrderAmount"); }
    public BigDecimal getMaxDiscountAmount() { return maxDiscountAmount; }
    public void setMaxDiscountAmount(BigDecimal v) { maxDiscountAmount = v; present.add("maxDiscountAmount"); }
    public Integer getUsageLimit() { return usageLimit; }
    public void setUsageLimit(Integer v) { usageLimit = v; present.add("usageLimit"); }
    public String getStartDate() { return startDate; }
    public void setStartDate(String v) { startDate = v; present.add("startDate"); }
    public String getEndDate() { return endDate; }
    public void setEndDate(String v) { endDate = v; present.add("endDate"); }

    @JsonProperty("isActive")
    public Boolean getIsActive() { return isActive; }

    @JsonProperty("isActive")
    public void setIsActive(Boolean v) { isActive = v; present.add("isActive"); }
  }

  /** code, discountType, discountValue bắt buộc khi tạo. */
  public static class CreateCouponDto extends CouponFields {
    @NotNull @Override public String getCode() { return code; }
    @NotNull @Override public String getDiscountType() { return discountType; }
    @NotNull @Override public BigDecimal getDiscountValue() { return discountValue; }
  }

  /** PartialType(CreateCouponDto). */
  public static class UpdateCouponDto extends CouponFields {}

  public record ValidateCouponDto(
      @NotNull @Size(min = 1, max = 50) String code,
      @NotNull @DecimalMin("0") BigDecimal orderAmount) {}

  public record SaveCouponDto(@NotNull @Size(min = 1, max = 50) String code) {}

  /**
   * Đọc chuỗi ngày giờ như {@code new Date(str)} của JS + @IsDateString: ISO-8601 đầy đủ (Z / offset),
   * chỉ ngày (UTC 00:00) hoặc không có múi giờ (giờ địa phương). Sai định dạng → 400.
   */
  public static Instant parseDate(String field, String value) {
    if (value == null || value.isEmpty()) return null;
    String v = value.trim();
    try {
      return OffsetDateTime.parse(v).toInstant();
    } catch (RuntimeException ignored) {
      // thử định dạng khác
    }
    try {
      return LocalDate.parse(v).atStartOfDay(ZoneOffset.UTC).toInstant();
    } catch (RuntimeException ignored) {
      // thử định dạng khác
    }
    try {
      return LocalDateTime.parse(v).atZone(ZoneId.systemDefault()).toInstant();
    } catch (RuntimeException ignored) {
      throw ApiException.withBody(org.springframework.http.HttpStatus.BAD_REQUEST,
          field + " must be a valid ISO 8601 date string",
          vn.shopnova.common.error.ErrorBodies.of(org.springframework.http.HttpStatus.BAD_REQUEST,
              java.util.List.of(field + " must be a valid ISO 8601 date string")));
    }
  }
}
