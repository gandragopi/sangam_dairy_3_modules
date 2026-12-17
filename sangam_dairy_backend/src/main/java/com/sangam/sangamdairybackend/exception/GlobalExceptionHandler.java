package com.sangam.sangamdairybackend.exception;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class GlobalExceptionHandler {


    @ExceptionHandler({
            org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.HandlerMethodValidationException.class,
            jakarta.validation.ConstraintViolationException.class
    })
    public ResponseEntity<Map<String, String>> handleInvalidRequest(
            Exception ex) {

        return error(
                HttpStatus.BAD_REQUEST,
                "Invalid request."
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(
            IllegalArgumentException ex) {

        return error(
                HttpStatus.BAD_REQUEST,
                "Invalid request."
        );
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(
            NoSuchElementException ex) {

        return error(
                HttpStatus.NOT_FOUND,
                "Resource not found."
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatus(
            ResponseStatusException ex) {

        HttpStatusCode status = ex.getStatusCode();

        String message = switch (status.value()) {

            case 400 -> "Invalid request.";
            case 401 -> "Authentication required.";
            case 403 -> "Access denied.";
            case 404 -> "Resource not found.";
            case 405 -> "Method not allowed.";
            case 409 -> "Request conflicts with current data.";
            case 413 -> "Request is too large.";
            case 415 -> "Unsupported media type.";
            case 422 -> "Request could not be processed.";
            case 429 -> "Too many requests.";
            case 502 -> "Upstream service unavailable.";
            case 503 -> "Service temporarily unavailable.";
            case 504 -> "Upstream service timed out.";

            default -> status.is5xxServerError()
                    ? "An internal service error occurred."
                    : "Request could not be completed.";
        };

        return ResponseEntity
                .status(status)
                .headers(ex.getHeaders())
                .cacheControl(CacheControl.noStore())
                .body(Map.of("error", message));
    }

    private ResponseEntity<Map<String, String>> error(
            HttpStatusCode status,
            String message) {

        return ResponseEntity
                .status(status)
                .cacheControl(CacheControl.noStore())
                .body(Map.of("error", message));
    }
}
