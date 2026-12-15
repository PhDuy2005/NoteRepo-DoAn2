package com.uit.se.doan2.edumate.common.dto;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.uit.se.doan2.edumate.common.error.ApiError;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record RestResponse<T>(int statusCode, ErrorDetails error, String message, T data) {
    public record ErrorDetails(String code, String requestId, Map<String, String> fieldErrors, Object details) {}

    public static <T> RestResponse<T> success(int status, String message, T data) {
        return new RestResponse<>(status, null, message, data);
    }

    public static RestResponse<Void> failure(int status, ApiError apiError) {
        return new RestResponse<>(status,
                new ErrorDetails(apiError.code(), apiError.requestId(), apiError.fieldErrors(), apiError.details()),
                apiError.message(), null);
    }
}
