package com.tdb.prasadam.dto.request;

import com.tdb.prasadam.util.Names;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** A missing active flag means active. */
public record CreateItemRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        @Pattern(regexp = Names.PATTERN, message = Names.MESSAGE)
        String name,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be greater than zero")
        @Digits(integer = 8, fraction = 2, message = "Price allows up to 8 digits and 2 decimal places")
        BigDecimal price,

        Boolean active) {}
