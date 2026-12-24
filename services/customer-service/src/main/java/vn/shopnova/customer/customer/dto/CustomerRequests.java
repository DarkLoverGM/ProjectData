package vn.shopnova.customer.customer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** DTO của /api/customers/** (tương đương customer.dto.ts). */
public final class CustomerRequests {
  private CustomerRequests() {}

  static final String DATE =
      "^\\d{4}-\\d{2}-\\d{2}(T\\d{2}:\\d{2}(:\\d{2}(\\.\\d{1,9})?)?(Z|[+-]\\d{2}:?\\d{2})?)?$";

  public record CreateCustomer(
      @NotNull(message = "must be a string")
          @Size(min = 1, max = 120, message = "must be longer than or equal to 1 and shorter than or equal to 120 characters")
          String fullName,
      @Size(min = 6, max = 20, message = "must be longer than or equal to 6 and shorter than or equal to 20 characters")
          String phone,
      @Pattern(regexp = Validators.EMAIL, message = "must be an email") String email,
      @Size(max = 255, message = "must be shorter than or equal to 255 characters") String address,
      @Size(max = 100, message = "must be shorter than or equal to 100 characters") String city,
      @Size(max = 100, message = "must be shorter than or equal to 100 characters") String district,
      @Size(max = 100, message = "must be shorter than or equal to 100 characters") String ward,
      @Pattern(regexp = DATE, message = "must be a valid ISO 8601 date string") String dateOfBirth,
      @Pattern(regexp = "^(male|female|other)$", message = "must be one of the following values: male, female, other")
          String gender) {

    public UpdateCustomer asUpdate() {
      return new UpdateCustomer(fullName, phone, email, address, city, district, ward, dateOfBirth, gender);
    }
  }

  /** PartialType(CreateCustomerDto): field null/không gửi = giữ nguyên. */
  public record UpdateCustomer(
      @Size(min = 1, max = 120, message = "must be longer than or equal to 1 and shorter than or equal to 120 characters")
          String fullName,
      @Size(min = 6, max = 20, message = "must be longer than or equal to 6 and shorter than or equal to 20 characters")
          String phone,
      @Pattern(regexp = Validators.EMAIL, message = "must be an email") String email,
      @Size(max = 255, message = "must be shorter than or equal to 255 characters") String address,
      @Size(max = 100, message = "must be shorter than or equal to 100 characters") String city,
      @Size(max = 100, message = "must be shorter than or equal to 100 characters") String district,
      @Size(max = 100, message = "must be shorter than or equal to 100 characters") String ward,
      @Pattern(regexp = DATE, message = "must be a valid ISO 8601 date string") String dateOfBirth,
      @Pattern(regexp = "^(male|female|other)$", message = "must be one of the following values: male, female, other")
          String gender) {}
}
