package com.uit.se.doan2.edumate.common.error;

import java.util.Map;

public record ApiError(String code, String message, String requestId, Map<String, String> fieldErrors) {
}
