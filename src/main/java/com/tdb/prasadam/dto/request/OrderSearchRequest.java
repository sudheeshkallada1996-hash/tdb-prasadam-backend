package com.tdb.prasadam.dto.request;

import com.tdb.prasadam.entity.OrderStatus;
import com.tdb.prasadam.util.PhoneNumbers;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Every filter is optional and they combine. Use either page, from 1, or beforeId. */
public record OrderSearchRequest(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate collectionDate,

        OrderStatus status,

        @Schema(example = "9876543210")
        @Pattern(regexp = PhoneNumbers.PATTERN, message = PhoneNumbers.MESSAGE)
        String phone,

        @Schema(defaultValue = "1")
        @Min(value = 1, message = "Page must be at least 1")
        @Max(value = 100_000, message = "Page must be at most 100000")
        Integer page,

        @Schema(defaultValue = "20")
        @Min(value = 1, message = "Size must be at least 1")
        @Max(value = 100, message = "Size must be at most 100")
        Integer size,

        @Schema(description = "The nextBeforeId of the previous page. Continues exactly after it, whatever changed since")
        @Min(value = 1, message = "beforeId must be at least 1")
        Long beforeId) {

    public OrderSearchRequest {
        page = page == null && beforeId == null ? Integer.valueOf(1) : page;
        size = size == null ? 20 : size;
        // An unescaped + in a URL arrives as a leading space.
        phone = phone == null ? null : phone.strip();
    }

    public OrderSearchRequest withPhone(String only) {
        return new OrderSearchRequest(collectionDate, status, only, page, size, beforeId);
    }
}
