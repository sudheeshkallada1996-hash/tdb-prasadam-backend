package com.tdb.prasadam.dto.request;

import com.tdb.prasadam.entity.StaffRole;
import com.tdb.prasadam.util.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record GrantRoleRequest(
        @Schema(example = "9876543210")
        @NotNull(message = "Phone number is required")
        @Pattern(regexp = PhoneNumbers.PATTERN, message = PhoneNumbers.MESSAGE)
        String phone,

        @NotNull(message = "Role is required")
        StaffRole role,

        @Schema(description = "With password, creates a login. Only for a mobile number that is new")
        @Pattern(regexp = Credentials.USERNAME_PATTERN, message = Credentials.USERNAME_MESSAGE)
        String username,

        @Size(min = 8, max = 72, message = Credentials.PASSWORD_MESSAGE)
        String password) {}
