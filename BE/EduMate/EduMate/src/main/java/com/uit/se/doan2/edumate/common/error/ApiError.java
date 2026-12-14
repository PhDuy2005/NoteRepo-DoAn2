package com.uit.se.doan2.edumate.common.error;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ApiError(String code, String message, String requestId, Map<String, String> fieldErrors,
        @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, Object> details) {
    public ApiError(String code, String message, String requestId, Map<String, String> fieldErrors) {
        this(code, message, requestId, fieldErrors, null);
    }
}
