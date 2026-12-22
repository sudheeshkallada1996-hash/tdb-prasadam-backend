package com.tdb.prasadam.exception;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Messages passed here are safe for the caller to see. */
public class BusinessException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final HashMap<String, String> errors;

    public BusinessException(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    /** Errors are keyed by request field name. */
    public BusinessException(HttpStatus status, String code, String message, Map<String, String> errors) {
        super(message);
        this.status = status;
        this.code = code;
        this.errors = new HashMap<>(errors);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public Map<String, String> errors() {
        return Collections.unmodifiableMap(errors);
    }
}
