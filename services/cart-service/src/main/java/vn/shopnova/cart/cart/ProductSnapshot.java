package vn.shopnova.cart.cart;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

/** Phần của ProductSnapshot (product-service /internal/products/lookup) mà giỏ hàng cần. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductSnapshot(
    String id,
    String name,
    String slug,
    BigDecimal price,
    BigDecimal salePrice,
    int stock,
    String thumbnailUrl,
    List<String> images,
    @JsonProperty("isActive") boolean isActive) {}
