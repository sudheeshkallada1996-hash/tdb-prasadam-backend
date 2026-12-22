package com.tdb.prasadam.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** The limit for one date, used in place of the item's own. Zero closes bookings for the date. */
public record SetLimitRequest(
        @NotNull(message = "Daily limit is required")
        @Min(value = 0, message = "Daily limit must not be negative")
        @Max(value = 1_000_000, message = "Daily limit must be at most 1000000")
        Integer dailyLimit) {}
