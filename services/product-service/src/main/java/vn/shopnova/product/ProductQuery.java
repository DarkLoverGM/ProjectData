package vn.shopnova.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import vn.shopnova.product.common.Slugs;

/** Tham số GET /api/products (ProductQueryDto). */
public record ProductQuery(
    Integer page,
    Integer limit,
    String q,
    @Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID") String categoryId,
    @Pattern(regexp = Slugs.UUID_REGEX, message = "must be a UUID") String brandId,
    @DecimalMin(value = "0", message = "must not be less than 0") BigDecimal minPrice,
    @DecimalMin(value = "0", message = "must not be less than 0") BigDecimal maxPrice,
    String featured,
    String includeInactive,
    String specs,
    @Pattern(
            regexp = "newest|price_asc|price_desc|best_selling|rating",
            message = "must be one of the following values: newest, price_asc, price_desc, best_selling, rating")
        String sort) {}
