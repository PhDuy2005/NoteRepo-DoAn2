package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.PlanWarning;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSummary;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanWarningRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.StudySessionRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningWorkerTransactions {
    private final PlanningRunRepository runs;
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final PlanWarningRepository warnings;
    private final StudySessionRepository logical;
    private final PlanningSnapshotService snapshots;
    private final StudentProfileRepository profiles;
    private final Clock clock;

    public PlanningWorkerTransactions(
            PlanningRunRepository runs,
            WeeklyStudyPlanRepository plans,
            PlanRevisionRepository revisions,
            PlanSessionRepository sessions,
            PlanWarningRepository warnings,
            StudySessionRepository logical,
            PlanningSnapshotService snapshots,
            StudentProfileRepository profiles,
            Clock clock) {
        this.runs = runs;
        this.plans = plans;
        this.revisions = revisions;
        this.sessions = sessions;
        this.warnings = warnings;
        this.logical = logical;
        this.snapshots = snapshots;
        this.profiles = profiles;
        this.clock = clock;
    }

    public record Claim(
            long id, long owner, java.time.LocalDate week, String token, Instant deadline) {}

    public record Captured(PlanningSnapshotService.Result inputs, Long draft) {}

    @Transactional
    public Claim claim() {
        var now = clock.instant();
        runs.expire(now);
        var candidates =
                new java.util.ArrayList<>(
                        runs.findTop20ByStatusAndLeaseUntilLessThanEqualOrderByCreatedAtAsc(
                                "RUNNING", now));
        candidates.addAll(runs.findTop20ByStatusOrderByCreatedAtAsc("QUEUED"));
        for (var run : candidates) {
            String token = UUID.randomUUID().toString();
            if (runs.claim(run.getId(), token, now.plusSeconds(20), now) == 1) {
                return new Claim(
                        run.getId(),
                        run.getOwnerId(),
                        run.getWeekStart(),
                        token,
                        run.getDeadlineAt());
            }
        }
        return null;
    }

    @Transactional
    public Captured capture(Claim c) {
        var snapshot = snapshots.assemble(c.owner(), c.week());
        var draft =
                plans.findByOwnerIdAndWeekStart(c.owner(), c.week())
                        .map(WeeklyStudyPlan::getDraftRevisionId)
                        .orElse(null);
        return new Captured(snapshot, draft);
    }

    @Transactional
    public void publish(Claim c, Captured captured, PlanningProvider.Result result) {
        profiles.findByOwnerForUpdate(c.owner()).orElseThrow();
        var live = snapshots.assemble(c.owner(), c.week());
        var existing = plans.findByOwnerIdAndWeekStart(c.owner(), c.week());
        var draft = existing.map(WeeklyStudyPlan::getDraftRevisionId).orElse(null);
        if (stale(live, captured, draft)) {
            runs.finish(c.id(), c.token(), "STALE", null, "STALE_PLAN", clock.instant());
            return;
        }
        var validation = PlanningEngine.validate(live.snapshot(), result.allocations());
        if (!validation.valid()) {
            runs.finish(c.id(), c.token(), "STALE", null, "PLAN_INVALID", clock.instant());
            return;
        }
        var now = clock.instant();
        // Claim CAS precedes writes, all in this transaction; a lost claim rolls back publication.
        if (runs.finish(c.id(), c.token(), "SUCCEEDED", null, null, now) != 1) {
            return;
        }
        var plan =
                existing.orElseGet(
                        () -> plans.saveAndFlush(new WeeklyStudyPlan(c.owner(), c.week(), now)));
        supersedePreviousDraft(c, plan);
        var revision =
                revisions.saveAndFlush(
                        PlanRevision.draft(
                                c.owner(),
                                plan.getId(),
                                plan.reserveRevisionNumber(now),
                                "GENERATE",
                                live.baseActiveRevisionId(),
                                live.inputVersion(),
                                live.snapshot().cutoff().atZone(live.snapshot().zone()).toInstant(),
                                now,
                                new tools.jackson.databind.ObjectMapper()
                                        .writeValueAsString(
                                                PlanningSummary.build(
                                                        live.snapshot(), validation, result)),
                                live.snapshot().rulesVersion(),
                                live.snapshot().zone().getId()));
        for (var a : result.allocations()) {
            boolean protectedAllocation = live.snapshot().protectedAllocations().contains(a);
            long sessionId =
                    protectedAllocation
                            ? a.id()
                            : logical.saveAndFlush(new StudySession(c.owner(), plan.getId(), now))
                                    .getId();
            sessions.save(
                    new PlanSession(
                            c.owner(),
                            plan.getId(),
                            revision.getId(),
                            sessionId,
                            a.taskId(),
                            a.start().atZone(live.snapshot().zone()).toInstant(),
                            a.end().atZone(live.snapshot().zone()).toInstant(),
                            a.pinned(),
                            result.provenance(),
                            null,
                            null,
                            now));
        }
        for (var warning : validation.warnings()) {
            Long taskId = warningTaskId(warning.code(), warning.evidence());
            warnings.save(
                    new PlanWarning(
                            c.owner(),
                            plan.getId(),
                            revision.getId(),
                            warning.code(),
                            "WARNING",
                            taskId,
                            null,
                            null,
                            now));
        }
        plan.publishDraft(revision.getId(), now);
        if (runs.attachRevision(c.id(), revision.getId()) != 1) {
            throw new IllegalStateException("Run receipt missing");
        }
    }

    private void supersedePreviousDraft(Claim c,
            com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan plan) {
        if (plan.getDraftRevisionId() != null) {
            revisions
                    .findByOwnerIdAndPlanIdAndId(c.owner(), plan.getId(), plan.getDraftRevisionId())
                    .orElseThrow()
                    .supersede();
        }
    }

    private static Long warningTaskId(String code, String evidence) {
        return switch (code) {
            case "RESIDUAL_BELOW_MINIMUM", "UNSCHEDULED_DEMAND" -> Long.valueOf(evidence);
            default -> null;
        };
    }

    private static boolean stale(PlanningSnapshotService.Result live, Captured captured, Long draft) {
        return live.inputVersion() != captured.inputs().inputVersion()
                || !Objects.equals(
                        live.baseActiveRevisionId(), captured.inputs().baseActiveRevisionId())
                || !Objects.equals(draft, captured.draft());
    }

    @Transactional
    public void fail(Claim c) {
        runs.finish(c.id(), c.token(), "FAILED", null, "GENERATION_FAILED", clock.instant());
    }
}
