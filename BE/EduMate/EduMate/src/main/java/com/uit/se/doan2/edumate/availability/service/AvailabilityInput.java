package com.uit.se.doan2.edumate.availability.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.availability.service.AvailabilityService.Input;
import com.uit.se.doan2.edumate.common.error.AppException;

final class AvailabilityInput {
    private AvailabilityInput() { }

    static Input parse(Map<String, Object> fields) {
        if (fields == null || !Set.of("title", "kind", "weekday", "localDate", "startMinute", "endMinute",
                "confirmBusyOverlap", "confirmationFingerprint").containsAll(fields.keySet())) {
            throw invalid();
        }
        String title = title(fields.get("title"));
        String kind = kind(fields.get("kind"));
        int start = number(fields.get("startMinute"));
        int end = number(fields.get("endMinute"));
        if (start < 0 || start >= end || end > 1440) {
            throw invalid();
        }
        Integer day = weekday(kind, fields.get("weekday"), fields.get("localDate"));
        LocalDate date = date(kind, fields.get("localDate"));
        Object confirmation = fields.getOrDefault("confirmBusyOverlap", false);
        Object fingerprint = fields.get("confirmationFingerprint");
        validateConfirmation(confirmation, fingerprint);
        return new Input(title, kind, day, date, start, end, (Boolean) confirmation, (String) fingerprint);
    }
    private static String title(Object value) {
        if (!(value instanceof String text) || text.trim().isEmpty() || text.trim().length() > 160) {
            throw invalid();
        }
        return text.trim();
    }
    private static String kind(Object value) {
        if (!(value instanceof String text) || !Set.of("WEEKLY", "ONE_OFF").contains(text)) {
            throw invalid();
        }
        return text;
    }
    private static int number(Object value) {
        if (!(value instanceof Integer number)) {
            throw invalid();
        }
        return number;
    }
    private static Integer weekday(String kind, Object day, Object date) {
        if ("WEEKLY".equals(kind)) {
            if (!validWeekday(day) || date != null) {
                throw invalid();
            }
            return (Integer) day;
        }
        if (day != null || !(date instanceof String)) {
            throw invalid();
        }
        return null;
    }
    private static boolean validWeekday(Object day) {
        return day instanceof Integer number && number >= 1 && number <= 7;
    }
    private static LocalDate date(String kind, Object value) {
        if ("WEEKLY".equals(kind)) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse((String) value);
            if (date.getYear() < 1000 || date.isAfter(LocalDate.of(9999, 12, 24))) {
                throw invalid();
            }
            return date;
        } catch (java.time.format.DateTimeParseException ex) {
            throw invalid();
        }
    }
    private static void validateConfirmation(Object confirmation, Object fingerprint) {
        if (!validConfirmationTypes(confirmation, fingerprint)) {
            throw invalid();
        }
        if (Boolean.TRUE.equals(confirmation) && !validFingerprint(fingerprint)) {
            throw invalid();
        }
        if (!Boolean.TRUE.equals(confirmation) && fingerprint != null) {
            throw invalid();
        }
    }
    static void validateWeek(LocalDate week) {
        if (week == null || week.getYear() < 1000 || week.isAfter(LocalDate.of(9999, 12, 24))
                || week.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw invalid();
        }
    }
    private static boolean validConfirmationTypes(Object confirmation, Object fingerprint) {
        return confirmation instanceof Boolean && (fingerprint == null || fingerprint instanceof String);
    }
    private static boolean validFingerprint(Object fingerprint) {
        return fingerprint instanceof String text && text.matches("[0-9a-f]{64}");
    }
    private static AppException invalid() {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "VALIDATION_FAILED");
    }
}
