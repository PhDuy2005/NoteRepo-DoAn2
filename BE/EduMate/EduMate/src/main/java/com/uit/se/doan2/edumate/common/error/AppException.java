package com.uit.se.doan2.edumate.common.error;

import java.util.Map;

import org.springframework.http.HttpStatus;

public class AppException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final Map<String, String> fieldErrors;
    private Map<String, Object> details;

    public AppException(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    public AppException(HttpStatus status, String code, String message, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = Map.copyOf(fieldErrors);
    }

    public AppException(HttpStatus status, String code, Map<String, Object> details) {
        this(status, code, code);
        this.details = Map.copyOf(details);
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }

    public String getCode() {
        return code;
    }
}
