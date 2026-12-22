package com.tdb.prasadam.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** Has no price or total field. The server works both out from its own items. */
public record PlaceOrderRequest(
        @NotBlank(message = "Devotee name is required")
        @Size(max = 120, message = "Devotee name must be at most 120 characters")
        @Pattern(regexp = "\\P{Cntrl}*", message = "Devotee name contains invalid characters")
        String devoteeName,

        @NotNull(message = "Phone number is required")
        @Pattern(regexp = "(?:\\+?91|0)?[ -]?[6-9](?:[ -]?\\d){9}",
                message = "Enter a valid 10-digit Indian mobile number")
        String phone,

        @NotNull(message = "Collection date is required")
        LocalDate collectionDate,

        @NotNull(message = "Collection counter is required")
        @Pattern(regexp = "[A-Za-z0-9_-]{1,32}", message = "Enter a valid counter code")
        String counterCode,

        @NotEmpty(message = "Add at least one item")
        @Size(max = 50, message = "An order can have at most 50 lines")
        List<@NotNull(message = "Line must not be empty") @Valid Line> lines) {

    public record Line(
            @NotNull(message = "Item is required")
            Long itemId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 1000, message = "Quantity must be at most 1000")
            Integer quantity) {}
}
