package com.bank.auditservice.exception;

import com.bank.auditservice.dto.response.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // Handles invalid dates like 2026-04-31 (April only has 30 days)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {

        String param = ex.getName();
        String value = ex.getValue() != null ? ex.getValue().toString() : "null";
        String message;

        if (ex.getRequiredType() != null
                && ex.getRequiredType().getSimpleName().equals("LocalDate")) {
            message = "Invalid date '" + value + "' for parameter '" + param + "'. "
                    + "Use YYYY-MM-DD and make sure the date exists "
                    + "(e.g. April has 30 days, use 2026-04-30 not 2026-04-31).";
        } else {
            message = "Invalid value '" + value + "' for parameter '" + param + "'.";
        }

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.failure(message));
    }

    // Handles missing required query params like &from= or &to=
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(
            MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.failure(
                        "Required parameter '" + ex.getParameterName() + "' is missing. "
                        + "Required: ?accountNumber=...&from=YYYY-MM-DD&to=YYYY-MM-DD"));
    }

    // Role mismatch — CUSTOMER hitting COMPLIANCE endpoint etc.
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(
            org.springframework.security.access.AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.failure(
                        "Access denied. This endpoint requires COMPLIANCE or ADMIN role."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneral(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.failure("Something went wrong: " + ex.getMessage()));
    }
}
