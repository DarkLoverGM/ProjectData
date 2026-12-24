package vn.shopnova.auth.user.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** PATCH /api/users/:id (admin). */
public record AdminUpdateUserRequest(
    @Size(min = 1, max = 100, message = "must be longer than or equal to 1 and shorter than or equal to 100 characters")
        String displayName,
    @Pattern(regexp = "^[a-zA-Z0-9_.]{3,50}$", message = "chỉ gồm chữ, số, dấu _ hoặc . (3-50 ký tự)")
        String username,
    @Pattern(regexp = Validators.URL, message = "must be a URL address") String avatarUrl,
    @Pattern(
            regexp = "^(admin|staff|shipper|seller|customer)$",
            message = "must be one of the following values: admin, staff, shipper, seller, customer")
        String role,
    Boolean isActive) {}
