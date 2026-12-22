package com.tdb.prasadam.dto.response;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(boolean success, int status, String code, String message,
                            Map<String, String> errors, String requestId, Instant timestamp) {

    public static ErrorResponse of(int status, String code, String message,
                                   Map<String, String> errors, String requestId) {
        return new ErrorResponse(false, status, code, message, Map.copyOf(errors), requestId, Instant.now());
    }
}
