package com.tdb.prasadam.dto.request;

import com.tdb.prasadam.util.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The code proves the caller has the phone, so nobody can claim another person's orders. */
public record RegisterRequest(
        @Schema(example = "9876543210")
        @NotNull(message = "Phone number is required")
        @Pattern(regexp = PhoneNumbers.PATTERN, message = PhoneNumbers.MESSAGE)
        String phone,

        @Schema(example = "123456")
        @NotNull(message = "Code is required")
        @Pattern(regexp = "[0-9]{6}", message = "Enter the 6-digit code")
        String code,

        @NotNull(message = "Username is required")
        @Pattern(regexp = Credentials.USERNAME_PATTERN, message = Credentials.USERNAME_MESSAGE)
        String username,

        @NotNull(message = "Password is required")
        @Size(min = 8, max = 72, message = Credentials.PASSWORD_MESSAGE)
        String password) {}
