package com.uit.se.doan2.edumate.task.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.task.domain.AcademicTask;

final class TaskInputValidator {
    private static final Set<String> FIELDS =
            Set.of("courseId", "title", "type", "deadlineAt", "estimatedMinutes", "importance");

    private TaskInputValidator() {}

    record Input(
            long courseId,
            String title,
            String type,
            Instant deadlineAt,
            int estimatedMinutes,
            byte importance) {}

    static Input parse(Map<String, Object> fields, AcademicTask old) {
        if (fields == null || fields.isEmpty() || !FIELDS.containsAll(fields.keySet())) {
            throw invalid("body");
        }
        try {
            long course = number(fields.getOrDefault("courseId", oldCourse(old))).longValueExact();
            String title = (String) fields.getOrDefault("title", oldTitle(old));
            String type = (String) fields.getOrDefault("type", oldType(old));
            Object d = fields.getOrDefault("deadlineAt", oldDeadline(old));
            Instant deadline =
                    OffsetDateTime.parse(d.toString()).toInstant().truncatedTo(ChronoUnit.MICROS);
            int estimate =
                    number(fields.getOrDefault("estimatedMinutes", oldEstimate(old)))
                            .intValueExact();
            byte importance =
                    number(fields.getOrDefault("importance", oldImportance(old)))
                            .movePointRight(1)
                            .byteValueExact();
            validateIdentity(course, title, type);
            validateEffort(estimate, importance);
            return new Input(course, title.trim(), type, deadline, estimate, importance);
        } catch (RuntimeException ex) {
            throw invalid("fields");
        }
    }

    private static Object oldCourse(AcademicTask task) {
        return task == null ? null : task.getCourseId();
    }

    private static Object oldTitle(AcademicTask task) {
        return task == null ? null : task.getTitle();
    }

    private static Object oldType(AcademicTask task) {
        return task == null ? null : task.getType();
    }

    private static Object oldDeadline(AcademicTask task) {
        return task == null ? null : task.getDeadlineAt().toString();
    }

    private static Object oldEstimate(AcademicTask task) {
        return task == null ? null : task.getEstimatedMinutes();
    }

    private static Object oldImportance(AcademicTask task) {
        return task == null ? null : BigDecimal.valueOf(task.getImportanceTenths(), 1);
    }

    private static BigDecimal number(Object input) {
        if (!(input instanceof Number)) {
            throw new IllegalArgumentException();
        }
        return new BigDecimal(input.toString());
    }

    private static void validateIdentity(long course, String title, String type) {
        if (course <= 0
                || title == null
                || title.isBlank()
                || title.length() > 200
                || !Set.of("ASSIGNMENT", "PROJECT", "EXAM_PREP", "OTHER").contains(type)) {
            throw new IllegalArgumentException();
        }
    }

    private static void validateEffort(int estimate, byte importance) {
        if (estimate <= 0 || importance < 10 || importance > 50) {
            throw new IllegalArgumentException();
        }
    }

    private static AppException invalid(String field) {
        return new AppException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED",
                "Request validation failed",
                Map.of(field, "Invalid value"));
    }
}
