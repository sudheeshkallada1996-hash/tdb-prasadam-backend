package com.tdb.prasadam.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Missing or null fields stay unchanged. */
public record UpdateItemRequest(
        @Size(max = 120, message = "Name must be at most 120 characters")
        @Pattern(regexp = "(?=.*\\S)\\P{Cntrl}*", message = "Name must not be blank or contain invalid characters")
        String name,

        @DecimalMin(value = "0.01", message = "Price must be greater than zero")
        @Digits(integer = 8, fraction = 2, message = "Price allows up to 8 digits and 2 decimal places")
        BigDecimal price,

        Boolean active) {}
