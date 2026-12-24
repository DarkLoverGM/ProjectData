package vn.shopnova.campaign.common;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** Tương đương {@code @IsUrl()} của class-validator (http/https/ftp, giao thức không bắt buộc). */
@Target({ElementType.FIELD, ElementType.TYPE_USE, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = HttpUrl.Validator.class)
public @interface HttpUrl {
  String message() default "must be a URL address";

  /** false = chấp nhận host không có tên miền cấp cao (vd localhost) */
  boolean requireTld() default true;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validator implements ConstraintValidator<HttpUrl, String> {
    private static final Set<String> PROTOCOLS = Set.of("http", "https", "ftp");
    private boolean requireTld;

    @Override
    public void initialize(HttpUrl a) {
      this.requireTld = a.requireTld();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext ctx) {
      if (value == null) return true;
      return isUrl(value, requireTld);
    }

    public static boolean isUrl(String value, boolean requireTld) {
      if (value.isBlank() || value.length() > 2083 || value.chars().anyMatch(Character::isWhitespace)) {
        return false;
      }
      String s = value.contains("://") ? value : "http://" + value;
      try {
        URI uri = new URI(s);
        String scheme = uri.getScheme();
        if (scheme == null || !PROTOCOLS.contains(scheme.toLowerCase(Locale.ROOT))) return false;
        String host = uri.getHost();
        if (host == null || host.isEmpty()) return false;
        if (requireTld) {
          int dot = host.lastIndexOf('.');
          if (dot <= 0 || dot == host.length() - 1) return false;
          String tld = host.substring(dot + 1);
          if (!tld.chars().allMatch(Character::isLetter) || tld.length() < 2) return false;
        }
        return true;
      } catch (Exception e) {
        return false;
      }
    }
  }
}
