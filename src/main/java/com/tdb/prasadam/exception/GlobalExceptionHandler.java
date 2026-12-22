package com.tdb.prasadam.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.dto.response.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<Object> business(BusinessException ex, WebRequest request) {
        return error(ex.status(), ex.code(), ex.getMessage(), Map.of(), HttpHeaders.EMPTY, request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> concurrentEdit(WebRequest request) {
        return error(HttpStatus.CONFLICT, "STALE_VERSION", "The record changed. Reload and try again.",
                Map.of(), HttpHeaders.EMPTY, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                            HttpStatusCode status, WebRequest request) {
        if (ex instanceof MethodArgumentNotValidException validation) {
            var errors = new LinkedHashMap<String, String>();
            validation.getBindingResult().getFieldErrors().forEach(field ->
                    errors.putIfAbsent(field.getField(), field.getDefaultMessage() == null
                            ? "Invalid value" : field.getDefaultMessage()));
            return error(status, "VALIDATION_ERROR", "Invalid request", errors, headers, request);
        }
        if (ex instanceof HttpMessageNotReadableException) {
            return error(status, "INVALID_JSON", "Missing or invalid JSON body", Map.of(), headers, request);
        }
        HttpStatus known = HttpStatus.resolve(status.value());
        String code = known == null ? "HTTP_ERROR" : known.name();
        String message = known == null ? "Request failed" : known.getReasonPhrase();
        return error(status, code, message, Map.of(), headers, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        log.error("Unhandled request failure", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred",
                Map.of(), HttpHeaders.EMPTY, request);
    }

    private ResponseEntity<Object> error(HttpStatusCode status, String code, String message,
                                         Map<String, String> fields, HttpHeaders headers, WebRequest request) {
        String id = (String) request.getAttribute(RequestIdFilter.ATTRIBUTE, WebRequest.SCOPE_REQUEST);
        return ResponseEntity.status(status).headers(headers)
                .body(ErrorResponse.of(status.value(), code, message, fields, id));
    }
}
