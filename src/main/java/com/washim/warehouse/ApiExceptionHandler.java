package com.washim.warehouse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import java.sql.SQLException;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalidInput(MethodArgumentNotValidException exception) {
        var field = exception.getBindingResult().getFieldError();
        String message = field == null ? "Invalid request" : field.getField() + ": " + field.getDefaultMessage();
        return error(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> invalidJson() {
        return error(HttpStatus.BAD_REQUEST, "Invalid JSON request");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> notFound(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", exception.getReason()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> databaseError(DataAccessException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                switch (sql.getErrorCode()) {
                    case 20001: return error(HttpStatus.CONFLICT, "Not enough available stock at this location");
                    case 20002: return error(HttpStatus.NOT_FOUND, "Pick task not found");
                    case 20003: return error(HttpStatus.CONFLICT, "Only an open pick task can be changed");
                    case 20004: return error(HttpStatus.BAD_REQUEST, "Invalid stock quantity");
                    case 1: return error(HttpStatus.CONFLICT, "This code already exists");
                    case 2291: return error(HttpStatus.NOT_FOUND, "Product or location does not exist");
                    case 2290: return error(HttpStatus.BAD_REQUEST, "Stock quantity exceeds the allowed range");
                    default: break;
                }
            }
        }
        log.error("Unexpected database error", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Could not complete the database operation");
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
