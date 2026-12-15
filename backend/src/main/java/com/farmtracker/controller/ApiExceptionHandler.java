package com.farmtracker.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Renders API errors as {status, error, message, path} with a readable message and without
 * stack traces, SQL, or exception class names.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, Object>> statusError(ResponseStatusException ex, HttpServletRequest request) {
        return body(ex.getStatusCode(), ex.getReason(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validationError(MethodArgumentNotValidException ex,
                                                        HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return body(HttpStatus.BAD_REQUEST, message.isEmpty() ? "The request is invalid" : message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, Object>> unreadable(HttpServletRequest request) {
        return body(HttpStatus.BAD_REQUEST,
                "The request body is missing, malformed, or contains an unsupported value", request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, Object>> typeMismatch(MethodArgumentTypeMismatchException ex,
                                                     HttpServletRequest request) {
        return body(HttpStatus.BAD_REQUEST, "Invalid value for " + ex.getName(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Map<String, Object>> badCredentials(HttpServletRequest request) {
        return body(HttpStatus.UNAUTHORIZED, "Invalid username, email, or password", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, Object>> integrity(HttpServletRequest request) {
        return body(HttpStatus.CONFLICT, "The record could not be saved because it conflicts with existing data",
                request);
    }

    public static Map<String, Object> errorBody(HttpStatusCode status, String message, String path) {
        var body = new LinkedHashMap<String, Object>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("error", status instanceof HttpStatus known ? known.getReasonPhrase() : "Error");
        body.put("message", message);
        body.put("path", path);
        return body;
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatusCode status, String message,
                                                            HttpServletRequest request) {
        return ResponseEntity.status(status).body(errorBody(status, message, request.getRequestURI()));
    }
}
