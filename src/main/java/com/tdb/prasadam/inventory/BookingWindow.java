package com.tdb.prasadam.inventory;

import com.tdb.prasadam.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Collection dates run from today in India to one year ahead. */
@Component
public class BookingWindow {
    private static final LocalDate EARLIEST_RECORD = LocalDate.of(2000, 1, 1);

    private final Clock businessClock;

    public BookingWindow(Clock businessClock) {
        this.businessClock = businessClock;
    }

    public void requireOpen(LocalDate date, String field) {
        if (date.isBefore(LocalDate.now(businessClock))) {
            throw invalid(field, "Date must be today or later");
        }
        requireViewable(date, field);
    }

    /** Past dates can still be viewed. */
    void requireViewable(LocalDate date, String field) {
        if (date.isBefore(EARLIEST_RECORD)) {
            throw invalid(field, "Date is too far in the past");
        }
        if (date.isAfter(LocalDate.now(businessClock).plusYears(1))) {
            throw invalid(field, "Date must be within one year");
        }
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request",
                Map.of(field, message));
    }
}
