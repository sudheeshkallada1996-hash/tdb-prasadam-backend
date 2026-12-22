package com.tdb.prasadam.dto.request;

import com.tdb.prasadam.util.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpRequest(
        @Schema(example = "9000000001")
        @NotNull(message = "Phone number is required")
        @Pattern(regexp = PhoneNumbers.PATTERN, message = PhoneNumbers.MESSAGE)
        String phone) {}
