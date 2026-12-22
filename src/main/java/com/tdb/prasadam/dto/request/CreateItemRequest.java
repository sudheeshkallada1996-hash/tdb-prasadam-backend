package com.tdb.prasadam.dto.request;

import com.tdb.prasadam.util.Names;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** A missing active flag means active. A missing daily limit means unlimited. */
public record CreateItemRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        @Pattern(regexp = Names.PATTERN, message = Names.MESSAGE)
        String name,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be greater than zero")
        @Digits(integer = 8, fraction = 2, message = "Price allows up to 8 digits and 2 decimal places")
        BigDecimal price,

        @Min(value = 0, message = "Daily limit must not be negative")
        @Max(value = 1_000_000, message = "Daily limit must be at most 1000000")
        Integer dailyLimit,

        Boolean active) {}
