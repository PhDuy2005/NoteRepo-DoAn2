package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.PlanWarning;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.engine.PlanningSummary;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanWarningRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.StudySessionRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningWorkerTransactions {
    private TraceRecorder trace;

    @org.springframework.beans.factory.annotation.Autowired
    public void setTraceRecorder(TraceRecorder trace) {
        this.trace = trace;
    }

    private final PlanningRunRepository runs;
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final PlanWarningRepository warnings;
    private final StudySessionRepository logical;
    private final PlanningSnapshotService snapshots;
    private final StudentProfileRepository profiles;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final Duration computeBudget;

    public PlanningWorkerTransactions(
            PlanningRunRepository runs,
            WeeklyStudyPlanRepository plans,
            PlanRevisionRepository revisions,
            PlanSessionRepository sessions,
            PlanWarningRepository warnings,
            StudySessionRepository logical,
            PlanningSnapshotService snapshots,
            StudentProfileRepository profiles,
            Clock clock,
            ApplicationEventPublisher events,
            @Value("${edumate.planning.compute-budget}") Duration computeBudget) {
        this.runs = runs;
        this.plans = plans;
        this.revisions = revisions;
        this.sessions = sessions;
        this.warnings = warnings;
        this.logical = logical;
        this.snapshots = snapshots;
        this.profiles = profiles;
        this.clock = clock;
        this.events = events;
        if (computeBudget.isZero() || computeBudget.isNegative()) {
            throw new IllegalArgumentException("Planning compute budget must be positive");
        }
        this.computeBudget = computeBudget;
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
            var leaseUntil = leaseUntil(now, run.getDeadlineAt(), computeBudget);
            if (runs.claim(run.getId(), token, leaseUntil, now) == 1) {
                events.publishEvent(new PlanningRunService.View(run.getId(), run.getWeekStart(),
                        "RUNNING", null, null));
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

    static Instant leaseUntil(Instant now, Instant deadline, Duration budget) {
        var remaining = Duration.between(now, deadline);
        var minimumLease = Duration.ofSeconds(20);
        var completionMargin = Duration.ofSeconds(8);
        if (budget.compareTo(remaining.minus(completionMargin)) >= 0
                || minimumLease.compareTo(remaining) >= 0) {
            return deadline;
        }
        var lease = budget.plus(completionMargin);
        return now.plus(lease.compareTo(minimumLease) < 0 ? minimumLease : lease);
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

    private void recordValidation(TraceContext runId, PlanningEngine.Result validation, long started) {
        if (trace != null && runId != null) {
            trace.recordVerifier(runId, validation.valid(), validation.violations(),
                    java.util.Map.of("role", "verifier", "duration_ms", (System.nanoTime() - started) / 1000000,
                            "decision", validation.valid() ? "accepted_by_validator" : "rejected_by_validator"));
        }
    }

    @Transactional
    public void publish(Claim c, Captured captured, PlanningProvider.Result result) {
        publish(c, captured, result, null);
    }

    @Transactional
    public void publish(Claim c, Captured captured, PlanningProvider.Result result, TraceContext runId) {
        profiles.findByOwnerForUpdate(c.owner()).orElseThrow();
        var live = snapshots.assemble(c.owner(), c.week());
        var existing = plans.findByOwnerIdAndWeekStart(c.owner(), c.week());
        var draft = existing.map(WeeklyStudyPlan::getDraftRevisionId).orElse(null);
        if (stale(live, captured, draft)) {
            finish(c, "STALE", "STALE_PLAN");
            return;
        }
        long verifyStarted = System.nanoTime();
        var validation = PlanningEngine.validate(live.snapshot(), result.allocations());
        recordValidation(runId, validation, verifyStarted);
        if (!validation.valid()) {
            finish(c, "STALE", "PLAN_INVALID");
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
        var mapper = new ObjectMapper();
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
                                mapper.writeValueAsString(
                                                PlanningSummary.build(
                                                        live.snapshot(), validation, result)),
                                live.snapshot().rulesVersion(),
                                live.snapshot().zone().getId()));
        var tasks = live.snapshot().tasks().stream()
                .collect(Collectors.toMap(TaskDemand::id, Function.identity()));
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
                            mapper.writeValueAsString(PlanningSummary.sessionReason(
                                    a, tasks.get(a.taskId()), live.snapshot(), protectedAllocation)),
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
        events.publishEvent(new PlanningRunService.View(c.id(), c.week(), "SUCCEEDED", revision.getId(), null));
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
        finish(c, "FAILED", "GENERATION_FAILED");
    }

    private void finish(Claim claim, String status, String error) {
        if (runs.finish(claim.id(), claim.token(), status, null, error, clock.instant()) == 1) {
            events.publishEvent(new PlanningRunService.View(claim.id(), claim.week(), status, null, error));
        }
    }
}
