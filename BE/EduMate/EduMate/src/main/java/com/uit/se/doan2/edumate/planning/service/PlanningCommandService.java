package com.uit.se.doan2.edumate.planning.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.CommandReceipt;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningCommandService {
    private static final String STALE_PLAN = "STALE_PLAN";

    private static final String APPLY = "PLAN_APPLY", DISCARD = "PLAN_DISCARD";
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final StudentProfileRepository profiles;
    private final CommandReceiptRepository receipts;
    private final Clock clock;
    private final ObjectMapper mapper;
    private final PlanningSnapshotService snapshots;
    private final ManualSessionValidation manualValidation;
    private final com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository runs;
    private final ReplanSignals replanSignals;
    private final ReplanApplyValidation replanValidation;
    private ExplanationOrigin explanationOrigin;

    public PlanningCommandService(
            WeeklyStudyPlanRepository plans,
            PlanRevisionRepository revisions,
            PlanSessionRepository sessions,
            StudentProfileRepository profiles,
            CommandReceiptRepository receipts,
            Clock clock,
            ObjectMapper mapper,
            PlanningSnapshotService snapshots,
            ManualSessionValidation manualValidation,
            com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository runs,
            ReplanSignals replanSignals) {
        this.plans = plans;
        this.revisions = revisions;
        this.sessions = sessions;
        this.profiles = profiles;
        this.receipts = receipts;
        this.clock = clock;
        this.mapper = mapper;
        this.snapshots = snapshots;
        this.manualValidation = manualValidation;
        this.runs = runs;
        this.replanSignals = replanSignals;
        this.replanValidation = new ReplanApplyValidation(sessions, clock, manualValidation);
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setExplanationOrigin(ExplanationOrigin value) {
        explanationOrigin = value;
        replanValidation.setExplanationOrigin(value);
    }

    public record Receipt(
            long planId, long revisionId, long inputVersion, java.time.Instant appliedAt) {}

    @Transactional
    public Receipt apply(long owner, long planId, long revisionId, String match, String key) {
        requireKey(key);
        var hash = hash("apply|" + planId + "|" + revisionId + "|" + match);
        var profile =
                profiles.findByOwnerForUpdate(owner).orElseThrow(PlanningCommandService::missing);
        var replay = replay(owner, APPLY, key, hash, Receipt.class);
        if (replay != null) {
            return replay;
        }
        long version = parse(match);
        if (profile.getInputVersion() != version) {
            throw conflict(STALE_PLAN);
        }
        var plan =
                plans.findByOwnerIdAndIdForUpdate(owner, planId)
                        .orElseThrow(PlanningCommandService::missing);
        var rev =
                revisions
                        .findByOwnerIdAndPlanIdAndId(owner, planId, revisionId)
                        .orElseThrow(PlanningCommandService::missing);
        validateDraft(plan, rev, revisionId, version);
        var live = snapshots.assemble(owner, plan.getWeekStart());
        validateLive(live, plan, version);
        var rows =
                sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                        owner, planId, revisionId);
        var replanRun = "REPLAN".equals(rev.getSource())
                ? runs.findByOwnerIdAndRevisionIdAndMode(owner, revisionId, "REPLAN")
                    .orElseThrow(() -> conflict(STALE_PLAN)) : null;
        if (replanRun != null) {
            replanValidation.validateRun(replanRun, plan, rev);
            replanValidation.validateReplan(owner, profile, plan, rev, rows, live);
            var weekEnd = plan.getWeekStart().plusWeeks(1)
                    .atStartOfDay(java.time.ZoneId.of(profile.getTimezone())).toInstant();
            guardReplanCommit(clock, weekEnd);
        }
        if ("MANUAL_DRAFT".equals(rev.getSource())) {
            new ManualOriginApplyValidation(sessions, revisions, manualValidation, explanationOrigin)
                    .validateManualOrigins(owner, planId, rev, rows);
        }
        validateAllocations(owner, profile, live, rows, "MANUAL_DRAFT".equals(rev.getSource()));
        var now = clock.instant();
        if (plan.getActiveRevisionId() != null) {
            revisions.findByOwnerIdAndPlanIdAndId(owner, planId, plan.getActiveRevisionId())
                    .orElseThrow(PlanningCommandService::missing)
                    .supersede();
        }
        rev.apply(now);
        plan.applyDraft(revisionId, now);
        if (replanRun != null) {
            replanSignals.acknowledge(owner, plan.getWeekStart(), planId, revisionId, replanRun.getId());
        }
        profile.bumpInputVersion();
        var result = new Receipt(planId, revisionId, profile.getInputVersion(), now);
        save(owner, APPLY, key, hash, (short) 200, result);
        return result;
    }

    static void guardReplanCommit(Clock clock, java.time.Instant weekEnd) {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void beforeCommit(boolean readOnly) {
                        if (!clock.instant().isBefore(weekEnd)) {
                            throw conflict("REPLAN_WINDOW_CLOSED");
                        }
                    }
                });
    }

    private void validateAllocations(long owner, StudentProfile profile, PlanningSnapshotService.Result live,
            List<PlanSession> rows, boolean manual) {
        if (rows.isEmpty() && !manual) {
            throw conflict("EMPTY_DRAFT");
        }
        var snapshot = live.snapshot();
        Set<Long> checkedIn = snapshot.protectedAllocations().stream()
                .filter(Allocation::checkedIn).map(Allocation::id).collect(Collectors.toSet());
        var validation = manual
                ? manualValidation.validate(owner, profile, snapshot,
                        rows.stream().map(ManualSessionValidation.Candidate::copy).toList(),
                        manualValidation.busyBlocks(owner), null).validation()
                : PlanningEngine.validate(snapshot, rows.stream().map(s -> new Allocation(
                        s.getLogicalSessionId(), s.getTaskId(),
                        LocalDateTime.ofInstant(s.getStartAt(), snapshot.zone()),
                        LocalDateTime.ofInstant(s.getEndAt(), snapshot.zone()), s.isPinned(),
                        checkedIn.contains(s.getLogicalSessionId()))).toList());
        if (!validation.valid()) {
            throw conflict("PLAN_INVALID");
        }
    }

    private void validateLive(
            PlanningSnapshotService.Result live,
            com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan plan, long version) {
        if (live.inputVersion() != version
                || !java.util.Objects.equals(
                        live.baseActiveRevisionId(), plan.getActiveRevisionId())) {
            throw conflict(STALE_PLAN);
        }
    }

    private void validateDraft(
            com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan plan,
            com.uit.se.doan2.edumate.planning.domain.PlanRevision rev,
            long revisionId, long version) {
        if (!"DRAFT".equals(rev.getState())
                || !java.util.Objects.equals(plan.getDraftRevisionId(), revisionId)) {
            throw conflict("DRAFT_NOT_CURRENT");
        }
        if (isArchiveDraft(rev)) {
            throw conflict("ARCHIVE_CONFIRMATION_REQUIRED");
        }
        if (rev.getInputVersion() != version
                || !java.util.Objects.equals(
                        rev.getBaseActiveRevisionId(), plan.getActiveRevisionId())) {
            throw conflict(STALE_PLAN);
        }
    }

    private boolean isArchiveDraft(com.uit.se.doan2.edumate.planning.domain.PlanRevision rev) {
        return rev.getSummaryJson() != null
                && rev.getSummaryJson().contains("\"archivePreparation\"");
    }

    @Transactional
    public void discard(long owner, long planId, long revisionId, String match) {
        var profile =
                profiles.findByOwnerForUpdate(owner).orElseThrow(PlanningCommandService::missing);
        long version = parse(match);
        if (profile.getInputVersion() != version) {
            throw conflict(STALE_PLAN);
        }
        var plan =
                plans.findByOwnerIdAndIdForUpdate(owner, planId)
                        .orElseThrow(PlanningCommandService::missing);
        var rev =
                revisions
                        .findByOwnerIdAndPlanIdAndId(owner, planId, revisionId)
                        .orElseThrow(PlanningCommandService::missing);
        if (!"DRAFT".equals(rev.getState())
                || !java.util.Objects.equals(plan.getDraftRevisionId(), revisionId)) {
            throw conflict("DRAFT_NOT_CURRENT");
        }
        if (rev.getInputVersion() != version) {
            throw conflict(STALE_PLAN);
        }
        rev.discard();
        plan.clearDraft(revisionId, clock.instant());
        profile.bumpInputVersion();
    }

    <T> T replay(long owner, String op, String key, String hash, Class<T> type) {
        var r = receipts.findByOwnerIdAndOperationAndIdempotencyKey(owner, op, key);
        if (r.isEmpty()) {
            return null;
        }
        if (!hash.equals(r.get().requestHash())) {
            throw conflict("IDEMPOTENCY_CONFLICT");
        }
        return mapper.readValue(r.get().responseJson(), type);
    }

    void save(long owner, String op, String key, String hash, short status, Object body) {
        receipts.save(
                new CommandReceipt(owner, op, key, hash, status, mapper.writeValueAsString(body)));
    }

    private static long parse(String h) {
        if (h == null) {
            throw new AppException(
                    HttpStatus.PRECONDITION_REQUIRED, "PRECONDITION_REQUIRED", "If-Match required");
        }
        if (!h.matches("\\\"input-(0|[1-9][0-9]*)\\\"")) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid If-Match");
        }
        try {
            return Long.parseLong(h.substring(7, h.length() - 1));
        } catch (NumberFormatException ex) {
            throw new AppException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid If-Match");
        }
    }

    static void requireKey(String k) {
        if (k == null || k.isBlank() || k.length() > 128) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid Idempotency-Key");
        }
    }

    static String hash(String s) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static AppException missing() {
        return new AppException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Resource not found");
    }

    private static AppException conflict(String code) {
        return new AppException(HttpStatus.CONFLICT, code, Map.of("code", code));
    }
}
