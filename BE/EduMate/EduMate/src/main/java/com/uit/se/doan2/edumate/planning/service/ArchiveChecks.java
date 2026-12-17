package com.uit.se.doan2.edumate.planning.service;

import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService.Confirmation;

final class ArchiveChecks {
    private static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    private ArchiveChecks() {}

    static String parseFingerprint(Map<String, Object> body) {
        if (body == null
                || body.size() != 1
                || !(body.get("confirmationFingerprint") instanceof String fingerprint)
                || fingerprint.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, VALIDATION_FAILED);
        }
        return fingerprint;
    }

    static long parseVersion(String match, boolean enabled) {
        if (!enabled) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "ARCHIVE_APPLY_UNAVAILABLE");
        }
        if (match == null) {
            throw error(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED");
        }
        if (!match.matches("\"input-(0|[1-9][0-9]*)\"")) {
            throw error(HttpStatus.BAD_REQUEST, VALIDATION_FAILED);
        }
        try {
            return Long.parseLong(match.substring(7, match.length() - 1));
        } catch (NumberFormatException ex) {
            throw error(HttpStatus.BAD_REQUEST, VALIDATION_FAILED);
        }
    }

    static long validateConfirmation(boolean enabled, String match, String key, Confirmation command) {
        if (!enabled) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "ARCHIVE_APPLY_UNAVAILABLE");
        }
        if (match == null) {
            throw error(HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED");
        }
        if (invalidConfirmation(match, key, command)) {
            throw error(HttpStatus.BAD_REQUEST, VALIDATION_FAILED);
        }
        long expected;
        try {
            expected = Long.parseLong(match.substring(7, match.length() - 1));
        } catch (NumberFormatException ex) {
            throw error(HttpStatus.BAD_REQUEST, VALIDATION_FAILED);
        }
        return expected;
    }

    private static boolean invalidConfirmation(String match, String key, Confirmation command) {
        return !match.matches("\"input-(0|[1-9][0-9]*)\"")
                || invalidKey(key) || invalidCommand(command);
    }

    private static boolean invalidKey(String key) {
        return key == null || key.isBlank() || key.length() > 128;
    }

    private static boolean invalidCommand(Confirmation command) {
        return command == null || command.confirmationFingerprint() == null
                || command.confirmationFingerprint().isBlank() || command.revisions() == null
                || command.revisions().stream().anyMatch(Objects::isNull);
    }

    static boolean hasOngoing(java.util.List<com.uit.se.doan2.edumate.planning.domain.PlanSession> rows,
            java.time.Instant now) {
        return rows.stream()
                .anyMatch(row -> !row.getStartAt().isAfter(now) && row.getEndAt().isAfter(now));
    }

    static boolean started(java.util.List<com.uit.se.doan2.edumate.planning.domain.PlanSession> rows,
            java.time.Instant now) {
        return rows.stream().anyMatch(row -> !row.getStartAt().isAfter(now));
    }

    static boolean matchesRevision(
            com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan plan,
            com.uit.se.doan2.edumate.planning.domain.PlanRevision rev,
            ArchivePreparationService.Revision item, long expected) {
        return Objects.equals(plan.getWeekStart(), item.weekStart())
                && Objects.equals(plan.getActiveRevisionId(), item.baseActiveRevisionId())
                && Objects.equals(plan.getDraftRevisionId(), item.revisionId())
                && Objects.equals(rev.getBaseActiveRevisionId(), item.baseActiveRevisionId())
                && rev.getInputVersion() == expected && "DRAFT".equals(rev.getState());
    }

    static boolean matchesDraft(com.uit.se.doan2.edumate.planning.domain.PlanRevision revision,
            long expected, Long base) {
        return "DRAFT".equals(revision.getState()) && revision.getInputVersion() == expected
                && Objects.equals(revision.getBaseActiveRevisionId(), base);
    }

    private static AppException error(HttpStatus status, String code) {
        return new AppException(status, code, code);
    }
}
