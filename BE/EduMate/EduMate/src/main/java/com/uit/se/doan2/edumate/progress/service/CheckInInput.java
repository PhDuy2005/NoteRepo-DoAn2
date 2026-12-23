package com.uit.se.doan2.edumate.progress.service;

import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;

public record CheckInInput(SessionOutcome outcome, Integer actualMinutes,
        Integer reportedRemainingMinutes, String note) {
    public static CheckInInput parse(JsonNode body) {
        if (!body.isObject()) {
            throw invalid("Nội dung check-in không hợp lệ.");
        }
        return new CheckInInput(parseOutcome(body.path("outcome")), readMinutes(body.path("actualMinutes")),
                readMinutes(body.path("reportedRemainingMinutes")), readNote(body.path("note")));
    }

    private static SessionOutcome parseOutcome(JsonNode value) {
        if (!value.isTextual()) {
            throw invalid("Chọn kết quả phiên học.");
        }
        try {
            return SessionOutcome.valueOf(value.asString());
        } catch (IllegalArgumentException invalid) {
            throw invalid("Kết quả phiên học không hợp lệ.");
        }
    }

    private static Integer readMinutes(JsonNode value) {
        if (value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw invalid("Số phút phải là số nguyên hợp lệ.");
        }
        return value.intValue();
    }

    private static String readNote(JsonNode value) {
        if (value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (!value.isTextual()) {
            throw invalid("Ghi chú phải là văn bản.");
        }
        return value.asString();
    }

    public CheckInInput normalize(int duration) {
        if (outcome == null) {
            throw invalid("Chọn kết quả phiên học.");
        }
        validateRemaining();
        String normalizedNote = normalizeNote(note);
        try {
            return new CheckInInput(outcome, outcome.actualMinutes(duration, actualMinutes),
                    reportedRemainingMinutes, normalizedNote);
        } catch (IllegalArgumentException invalid) {
            throw invalid(invalid.getMessage());
        }
    }

    private void validateRemaining() {
        if (reportedRemainingMinutes != null && (reportedRemainingMinutes < 0
                || outcome != SessionOutcome.PARTIALLY_COMPLETED)) {
            throw invalid("Ước lượng còn lại chỉ áp dụng cho phiên học một phần.");
        }
    }

    private static String normalizeNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String normalized = note.strip();
        if (normalized.length() > 500) {
            throw invalid("Ghi chú không được dài quá 500 ký tự.");
        }
        return normalized;
    }

    private static AppException invalid(String message) {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }
}
