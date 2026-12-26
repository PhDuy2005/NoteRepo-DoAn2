package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Input;
import com.uit.se.doan2.edumate.planning.service.ManualSessionValidation.Candidate;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

final class ManualSessionCandidate {
    private final AcademicTaskRepository tasks;

    ManualSessionCandidate(AcademicTaskRepository tasks) {
        this.tasks = tasks;
    }

    Candidate candidate(long owner, PlanSession current, Input input, Action action) {
        if (invalidInput(input)) {
            throw invalid();
        }
        var defaults = defaults(current);
        Long task = choose(input.taskId(), defaults.taskId());
        Instant start = choose(input.startAt(), defaults.startAt());
        Instant end = choose(input.endAt(), defaults.endAt());
        boolean pinned = choose(input.pinned(), defaults.pinned());
        if (!validSlot(task, start, end)) {
            throw invalid();
        }
        start = start.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        end = end.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        if (!start.isBefore(end)) {
            throw invalid();
        }
        boolean newSession = isNewSession(action, task, current);
        tasks.findByOwnerIdAndId(owner, task).orElseThrow(ManualSessionCandidate::missing);
        return new Candidate(newSession ? ManualSessionService.NEW_LOGICAL_ID : current.getLogicalSessionId(),
                task, start, end, pinned, null);
    }

    private static boolean invalidInput(Input input) {
        return input == null || empty(input);
    }

    private static Input defaults(PlanSession current) {
        return current == null ? new Input(null, null, null, false, null, null)
                : new Input(current.getTaskId(), current.getStartAt(), current.getEndAt(), current.isPinned(),
                        null, null);
    }

    private static boolean isNewSession(Action action, Long task, PlanSession current) {
        return action == Action.ADD || !task.equals(current.getTaskId());
    }

    private static <T> T choose(T proposed, T existing) {
        return proposed == null ? existing : proposed;
    }

    private static boolean empty(Input input) {
        return input.taskId() == null && input.startAt() == null && input.endAt() == null && input.pinned() == null;
    }

    private static boolean validSlot(Long task, Instant start, Instant end) {
        return task != null && task > 0 && start != null && end != null && start.isBefore(end);
    }

    private static AppException missing() {
        return new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy dữ liệu.");
    }

    private static AppException invalid() {
        return new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Thông tin phiên chưa hợp lệ.");
    }

}
