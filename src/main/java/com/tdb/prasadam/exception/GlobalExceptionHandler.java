package com.tdb.prasadam.exception;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.dto.response.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String LOCK_TIMEOUT = "55P03";
    private static final String DEADLOCK = "40P01";

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<Object> business(BusinessException ex, WebRequest request) {
        log.info("refused code={} status={}", ex.code(), ex.status().value());
        return error(ex.status(), ex.code(), ex.getMessage(), ex.errors(), HttpHeaders.EMPTY, request);
    }

    /** Thrown by @PreAuthorize inside the controller call, so the security filters do not see it. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> forbidden(WebRequest request) {
        log.info("refused code=FORBIDDEN status=403");
        return error(HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to do this",
                Map.of(), HttpHeaders.EMPTY, request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> concurrentEdit(WebRequest request) {
        return error(HttpStatus.CONFLICT, "STALE_VERSION", "The record changed. Reload and try again.",
                Map.of(), HttpHeaders.EMPTY, request);
    }

    /** Uses PostgreSQL error codes because Spring has no specific exception for a lock timeout. */
    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<Object> database(DataAccessException ex, WebRequest request) {
        String state = ex.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : null;
        if (UNIQUE_VIOLATION.equals(state)) {
            return error(HttpStatus.CONFLICT, "DUPLICATE_RECORD", "This record already exists",
                    Map.of(), HttpHeaders.EMPTY, request);
        }
        if (LOCK_TIMEOUT.equals(state) || DEADLOCK.equals(state)) {
            // The transaction rolled back, so the caller can safely retry.
            log.warn("Request gave up on a database lock, SQL state {}", state);
            return busy(request);
        }
        return unexpected(ex, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(@NonNull Exception ex, @Nullable Object body,
                                                            @NonNull HttpHeaders headers,
                                                            @NonNull HttpStatusCode status,
                                                            @NonNull WebRequest request) {
        if (ex instanceof MethodArgumentNotValidException validation) {
            var errors = new LinkedHashMap<String, String>();
            validation.getBindingResult().getFieldErrors().forEach(field ->
                    errors.putIfAbsent(field.getField(), field.isBindingFailure() || field.getDefaultMessage() == null
                            ? "Invalid value" : field.getDefaultMessage()));
            return error(status, "VALIDATION_ERROR", "Invalid request", errors, headers, request);
        }
        if (ex instanceof HttpMessageNotReadableException) {
            Map<String, String> errors = jsonErrors(ex.getCause());
            String message = errors.isEmpty() ? "Missing or invalid JSON body" : "The request body could not be read";
            return error(status, "INVALID_JSON", message, errors, headers, request);
        }
        HttpStatus known = HttpStatus.resolve(status.value());
        String code = known == null ? "HTTP_ERROR" : known.name();
        String message = known == null ? "Request failed" : known.getReasonPhrase();
        return error(status, code, message, Map.of(), headers, request);
    }

    /** All database connections are in use, or the database is down. Nothing was started. */
    @ExceptionHandler(CannotCreateTransactionException.class)
    ResponseEntity<Object> noConnection(CannotCreateTransactionException ex, WebRequest request) {
        log.warn("No database connection available: {}", ex.getMostSpecificCause().getMessage());
        return busy(request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        log.error("Unhandled request failure", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred",
                Map.of(), HttpHeaders.EMPTY, request);
    }

    /** Names the field that could not be read, for example lines[0].quantity. */
    private static Map<String, String> jsonErrors(Throwable cause) {
        if (!(cause instanceof JsonMappingException mapping) || mapping.getPath().isEmpty()) {
            return Map.of();
        }
        var field = new StringBuilder();
        for (JsonMappingException.Reference step : mapping.getPath()) {
            if (step.getFieldName() == null) {
                field.append('[').append(step.getIndex()).append(']');
            } else {
                field.append(field.isEmpty() ? "" : ".").append(step.getFieldName());
            }
        }
        return Map.of(field.toString(),
                mapping instanceof UnrecognizedPropertyException ? "Unknown field" : "Invalid value");
    }

    private ResponseEntity<Object> busy(WebRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "BUSY", "The service is busy. Try again shortly.",
                Map.of(), HttpHeaders.EMPTY, request);
    }

    private ResponseEntity<Object> error(HttpStatusCode status, String code, String message,
                                         Map<String, String> fields, HttpHeaders headers, WebRequest request) {
        String id = (String) request.getAttribute(RequestIdFilter.ATTRIBUTE, WebRequest.SCOPE_REQUEST);
        // A fixed type keeps the JSON body even when the caller asked for another format.
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(status.value(), code, message, fields, id));
    }
}
