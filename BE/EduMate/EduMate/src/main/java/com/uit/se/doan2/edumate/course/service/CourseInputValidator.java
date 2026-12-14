package com.uit.se.doan2.edumate.course.service;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;

final class CourseInputValidator {
    static final String NAME = "name";
    static final String CODE = "code";
    static final String INSTRUCTOR = "instructor";
    static final String COLOR = "color";
    private static final String BODY = "body";
    private static final Set<String> COURSE_FIELDS = Set.of(NAME, CODE, INSTRUCTOR, COLOR);
    private static final Set<String> ARCHIVE_FIELDS = Set.of("confirm", "confirmationFingerprint");

    record Fields(String name, String code, String instructor, String color) { }
    record ArchiveCommand(boolean confirm, String confirmationFingerprint) { }

    private CourseInputValidator() { }

    static Fields create(Map<String, Object> body) {
        Map<String, Object> fields = requireFields(body, COURSE_FIELDS, true);
        return new Fields(requiredText(fields.get(NAME), NAME, 160), optionalText(fields.get(CODE), CODE, 32),
                optionalText(fields.get(INSTRUCTOR), INSTRUCTOR, 120), requiredColor(fields.get(COLOR)));
    }

    static Map<String, Object> patch(Map<String, Object> body) {
        Map<String, Object> fields = requireFields(body, COURSE_FIELDS, false);
        if (fields.isEmpty()) {
            throw invalid(Map.of(BODY, "At least one editable field is required"));
        }
        Map<String, Object> normalized = new TreeMap<>();
        fields.forEach((field, value) -> normalized.put(field, switch (field) {
            case NAME -> requiredText(value, field, 160);
            case CODE -> optionalText(value, field, 32);
            case INSTRUCTOR -> optionalText(value, field, 120);
            case COLOR -> requiredColor(value);
            default -> throw new IllegalStateException("Unvalidated course field");
        }));
        return normalized;
    }

    static ArchiveCommand archive(Map<String, Object> body) {
        Map<String, Object> fields = requireFields(body, ARCHIVE_FIELDS, false);
        validateArchiveTypes(fields);
        boolean confirmed = Boolean.TRUE.equals(fields.get("confirm"));
        String fingerprint = archiveFingerprint(fields);
        requireConfirmed(confirmed, fingerprint);
        return new ArchiveCommand(true, fingerprint);
    }

    private static void validateArchiveTypes(Map<String, Object> fields) {
        if (fields.containsKey("confirm") && !(fields.get("confirm") instanceof Boolean)
                || fields.containsKey("confirmationFingerprint")
                        && !(fields.get("confirmationFingerprint") instanceof String)) {
            throw invalid(Map.of(BODY, "confirm must be boolean and confirmationFingerprint must be a string"));
        }
    }

    private static String archiveFingerprint(Map<String, Object> fields) {
        return fields.get("confirmationFingerprint") instanceof String value ? value : "";
    }

    private static void requireConfirmed(boolean confirmed, String fingerprint) {
        if (!confirmed || fingerprint.isBlank()) {
            throw new AppException(HttpStatus.CONFLICT, "ARCHIVE_CONFIRMATION_REQUIRED",
                    "A current archive preview must be confirmed");
        }
    }

    private static Map<String, Object> requireFields(Map<String, Object> body, Set<String> allowed, boolean required) {
        if (body == null) {
            throw invalid(Map.of(BODY, "JSON object required"));
        }
        var unknown = body.keySet().stream().filter(key -> !allowed.contains(key)).toList();
        if (!unknown.isEmpty()) {
            throw invalid(Map.of(BODY, "Unknown fields: " + String.join(",", unknown)));
        }
        if (required && body.isEmpty()) {
            throw invalid(Map.of(BODY, "Required fields are missing"));
        }
        return new TreeMap<>(body);
    }

    private static String requiredText(Object value, String field, int max) {
        if (!(value instanceof String text)) {
            throw invalid(Map.of(field, "Must be a string"));
        }
        String normalized = text.trim();
        if (normalized.isEmpty() || normalized.length() > max) {
            throw invalid(Map.of(field, "Must contain 1 to " + max + " characters after trimming"));
        }
        return normalized;
    }

    private static String optionalText(Object value, String field, int max) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof String text)) {
            throw invalid(Map.of(field, "Must be a string or null"));
        }
        String normalized = text.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > max) {
            throw invalid(Map.of(field, "Must be at most " + max + " characters after trimming"));
        }
        return normalized;
    }

    private static String requiredColor(Object value) {
        if (!(value instanceof String color) || !color.matches("^#[0-9A-Fa-f]{6}$")) {
            throw invalid(Map.of(COLOR, "Must match #RRGGBB"));
        }
        return color;
    }

    private static AppException invalid(Map<String, String> fields) {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Request validation failed", fields);
    }
}
