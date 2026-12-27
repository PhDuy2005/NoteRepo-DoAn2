package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;

final class ReplanApplyValidation {
    private static final String STALE_PLAN = "STALE_PLAN";
    private final PlanSessionRepository sessions;
    private final Clock clock;
    private final ManualSessionValidation validator;
    private ExplanationOrigin explanationOrigin;
    void setExplanationOrigin(ExplanationOrigin value) {
        this.explanationOrigin = value;
    }
    ReplanApplyValidation(PlanSessionRepository sessions, Clock clock, ManualSessionValidation validator) {
        this.sessions = sessions;
        this.clock = clock;
        this.validator = validator;
    }
    static void checkManualDraft(com.uit.se.doan2.edumate.planning.domain.PlanRevision base) {
        if ("REPLAN".equals(base.getSource())) {
            throw new AppException(HttpStatus.CONFLICT, "REPLAN_DRAFT_READ_ONLY",
                    "Bản nháp tái lập lịch chỉ được xem hoặc hủy.");
        }
    }
    void validateRun(com.uit.se.doan2.edumate.planning.domain.PlanningRun run,
            com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan plan,
            com.uit.se.doan2.edumate.planning.domain.PlanRevision revision) {
        if (!"SUCCEEDED".equals(run.getStatus()) || !plan.getWeekStart().equals(run.getWeekStart())
                || !java.util.Objects.equals(run.getAcceptedBaseRevisionId(), revision.getBaseActiveRevisionId())
                || !java.util.Objects.equals(run.getAcceptedInputVersion(), revision.getInputVersion())
                || !("CHANGED".equals(run.getReplanOutcome()) || "PARTIAL_CAPACITY".equals(run.getReplanOutcome()))) {
            throw conflict(STALE_PLAN);
        }
    }
    void validateReplan(long owner, StudentProfile profile,
            com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan plan,
            com.uit.se.doan2.edumate.planning.domain.PlanRevision rev, List<PlanSession> rows,
            PlanningSnapshotService.Result live) {
        var zone = java.time.ZoneId.of(profile.getTimezone());
        var now = clock.instant();
        var local = java.time.LocalDate.ofInstant(now, zone);
        if (!plan.getWeekStart().equals(local.minusDays(local.getDayOfWeek().getValue() - 1L))) {
            throw conflict("REPLAN_WINDOW_CLOSED");
        }
        if (rev.getBaseActiveRevisionId() == null) {
            throw conflict(STALE_PLAN);
        }
        var base = sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                owner, plan.getId(), rev.getBaseActiveRevisionId());
        var draftById = rows.stream().collect(Collectors.toMap(PlanSession::getLogicalSessionId, s -> s));
        var protectedIds = live.snapshot().protectedAllocations().stream()
                .map(Allocation::id).collect(Collectors.toSet());
        validateProtected(base, draftById, protectedIds, now);
        validateChange(base, rows, now);
    }

    private void validateProtected(List<PlanSession> base, java.util.Map<Long, PlanSession> draftById,
            java.util.Set<Long> protectedIds, java.time.Instant now) {
        for (var old : base) {
            validateProtectedRow(old, draftById.get(old.getLogicalSessionId()), protectedIds, now);
        }
    }

    private void validateProtectedRow(PlanSession old, PlanSession copy,
            java.util.Set<Long> protectedIds, java.time.Instant now) {
        if (copy != null && !sameProvenance(old, copy)) {
            throw conflict(STALE_PLAN);
        }
        boolean protectedRow = old.isPinned() || !old.getStartAt().isAfter(now)
                || protectedIds.contains(old.getLogicalSessionId());
        if (protectedRow && copy == null) {
            throw conflict(STALE_PLAN);
        }
    }

    private boolean sameProvenance(PlanSession old, PlanSession copy) {
        return old.sameExecution(copy) && old.isPinned() == copy.isPinned()
                && java.util.Objects.equals(old.getSource(), copy.getSource())
                && java.util.Objects.equals(old.getReasonFacts(), copy.getReasonFacts())
                && java.util.Objects.equals(explanationOrigin.copy(old), copy.getExplanationOriginRevisionId())
                && java.util.Objects.equals(explanationOrigin.copy(copy), copy.getExplanationOriginRevisionId())
                && java.util.Objects.equals(validator.copyOrigin(old.getOwnerId(), old),
                        copy.getOverrideOriginAllocationId())
                && java.util.Objects.equals(validator.copyOrigin(copy.getOwnerId(), copy),
                        copy.getOverrideOriginAllocationId());
    }

    private void validateChange(List<PlanSession> base, List<PlanSession> rows, java.time.Instant now) {
        var baseIds = base.stream().map(PlanSession::getLogicalSessionId).collect(Collectors.toSet());
        var before = ReplanSemanticSlot.counts(base.stream().map(row -> semantic(row, false)));
        var after = ReplanSemanticSlot.counts(rows.stream()
                .map(row -> semantic(row, !baseIds.contains(row.getLogicalSessionId()))));
        boolean oldEditable = base.stream().anyMatch(s -> !s.isPinned() && s.getStartAt().isAfter(now));
        boolean newEditable = rows.stream().anyMatch(s -> !s.isPinned() && s.getStartAt().isAfter(now));
        if (oldEditable && !newEditable) {
            throw conflict("DESTRUCTIVE_ZERO_ALLOCATION");
        }
        if (rows.isEmpty()) {
            throw conflict("EMPTY_DRAFT");
        }
        if (before.equals(after)) {
            throw conflict("NO_CHANGE");
        }
    }

    private ReplanSemanticSlot semantic(PlanSession row, boolean added) {
        if (added && row.getOverrideOriginAllocationId() != null) {
            throw conflict(STALE_PLAN);
        }
        Long effective = validator.copyOrigin(row.getOwnerId(), row);
        if (added && effective != null) {
            throw conflict(STALE_PLAN);
        }
        return ReplanSemanticSlot.of(row, effective);
    }

    private static AppException conflict(String code) {
        return new AppException(HttpStatus.CONFLICT, code, java.util.Map.of("code", code));
    }
}
