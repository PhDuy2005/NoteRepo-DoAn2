package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.PlanWarning;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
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
    private static final String FAILED = "FAILED";
    private static final String DEADLINE_EXCEEDED = "DEADLINE_EXCEEDED";
    private final ObjectMapper mapper = new ObjectMapper();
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
            ApplicationEventPublisher events) {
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
    }

    public record Claim(
            long id, long owner, LocalDate week, String token, Instant deadline,
            PlanningRunPolicy policy, Instant claimedAt) {
        public Claim(long id, long owner, LocalDate week, String token, Instant deadline) {
            this(id, owner, week, token, deadline, null, null);
        }
    }

    public record Captured(PlanningSnapshotService.Result inputs, Long draft) { }

    @Transactional
    public Claim claim() {
        expireDueRuns(clock.instant());
        var candidates = runs.findTop20ByStatusOrderByCreatedAtAsc("QUEUED");
        for (var run : candidates) {
            var now = clock.instant();
            String token = UUID.randomUUID().toString();
            var leaseUntil = run.getDeadlineAt();
            if (runs.claim(run.getId(), token, leaseUntil, now) == 1) {
                events.publishEvent(new PlanningRunService.View(run.getId(), run.getWeekStart(),
                        "RUNNING", null, null));
                return new Claim(
                        run.getId(),
                        run.getOwnerId(),
                        run.getWeekStart(),
                        token,
                        run.getDeadlineAt(), run.getPolicy(), now);
            }
        }
        return null;
    }

    private void expireDueRuns(Instant now) {
        for (var expired : runs.findTop100ByStatusInAndDeadlineAtLessThanEqualOrderByCreatedAtAsc(
                List.of("QUEUED", "RUNNING"), now)) {
            var accepted = expired.getCreatedAt();
            long elapsed = Duration.between(accepted, now).toMillis();
            boolean queued = expired.getClaimedAt() == null;
            Integer knownCount = queued ? 0 : null;
            var terminal = new PlanningRunTerminal(FAILED, DEADLINE_EXCEEDED, null, null,
                    queued ? elapsed : Duration.between(accepted, expired.getClaimedAt()).toMillis(),
                    queued ? 0L : null, elapsed, knownCount, knownCount, knownCount, null, null, 0, 0, queued);
            if (runs.expireOne(expired.getId(), terminal, now) == 1) {
                traceTerminalAfterCommit(null, terminal);
                events.publishEvent(new PlanningRunService.View(expired.getId(), expired.getWeekStart(),
                        FAILED, null, DEADLINE_EXCEEDED));
            }
        }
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
                    Map.of("role", "verifier", "duration_ms", (System.nanoTime() - started) / 1000000,
                            "decision", validation.valid() ? "accepted_by_validator" : "rejected_by_validator"));
        }
    }

    @Transactional
    public void publish(Claim c, Captured captured, PlanningProvider.Result result) {
        publish(c, captured, result, null, null);
    }

    @Transactional
    public void publish(Claim c, Captured captured, PlanningProvider.Result result, TraceContext runId,
            PlanningRunTerminal terminal) {
        if (!clock.instant().isBefore(c.deadline())) {
            fail(c, DEADLINE_EXCEEDED, runId, terminal);
            return;
        }
        profiles.findByOwnerForUpdate(c.owner()).orElseThrow();
        var live = snapshots.assemble(c.owner(), c.week());
        var existing = plans.findByOwnerIdAndWeekStart(c.owner(), c.week());
        var draft = existing.map(WeeklyStudyPlan::getDraftRevisionId).orElse(null);
        if (stale(live, captured, draft)) {
            finish(c, "STALE", "STALE_PLAN", terminal, runId);
            return;
        }
        long verifyStarted = System.nanoTime();
        var validation = PlanningEngine.validate(live.snapshot(), result.allocations());
        recordValidation(runId, validation, verifyStarted);
        if (!validation.valid()) {
            finish(c, "STALE", "PLAN_INVALID", terminal, runId);
            return;
        }
        var now = clock.instant();
        var plan =
                existing.orElseGet(
                        () -> plans.saveAndFlush(new WeeklyStudyPlan(c.owner(), c.week(), now)));
        var receipt = terminal == null
                ? new PlanningRunTerminal("SUCCESS", "COMPLETED", null, result.provenance(),
                        null, null, null, null, null, null, null, null, null, null, false)
                : terminal;
        long revision = storeDraft(c, live, plan, validation, result, receipt, now);
        finishPublish(c, runId, receipt, revision);
    }

    private long storeDraft(Claim c, PlanningSnapshotService.Result live, WeeklyStudyPlan plan,
            PlanningEngine.Result validation, PlanningProvider.Result result, PlanningRunTerminal receipt,
            Instant now) {
        supersedePreviousDraft(c, plan);
        var snapshot = live.snapshot();
        var summary = PlanningSummary.build(snapshot, validation, result, receipt.outcome());
        long revision = revisions.saveAndFlush(PlanRevision.draft(c.owner(), plan.getId(),
                plan.reserveRevisionNumber(now), "GENERATE", live.baseActiveRevisionId(), live.inputVersion(),
                snapshot.cutoff().atZone(snapshot.zone()).toInstant(), now, mapper.writeValueAsString(summary),
                snapshot.rulesVersion(), snapshot.zone().getId())).getId();
        storeSessions(c, snapshot, plan, revision, result, now);
        storeWarnings(c, plan, revision, validation.warnings(), now);
        plan.publishDraft(revision, now);
        // Flush every draft write before the final deadline and claim CAS.
        plans.flush();
        return revision;
    }

    private void storeSessions(Claim c, PlanningSnapshot snapshot, WeeklyStudyPlan plan, long revision,
            PlanningProvider.Result result, Instant now) {
        var tasks = snapshot.tasks().stream()
                .collect(Collectors.toMap(TaskDemand::id, Function.identity()));
        for (var a : result.allocations()) {
            boolean protectedAllocation = snapshot.protectedAllocations().contains(a);
            long sessionId =
                    protectedAllocation
                            ? a.id()
                            : logical.saveAndFlush(new StudySession(c.owner(), plan.getId(), now))
                                    .getId();
            sessions.save(
                    new PlanSession(
                            c.owner(),
                            plan.getId(),
                            revision,
                            sessionId,
                            a.taskId(),
                            a.start().atZone(snapshot.zone()).toInstant(),
                            a.end().atZone(snapshot.zone()).toInstant(),
                            a.pinned(),
                            result.provenance(),
                            mapper.writeValueAsString(PlanningSummary.sessionReason(
                                    a, tasks.get(a.taskId()), snapshot, protectedAllocation)),
                            null,
                            now));
        }
    }

    private void storeWarnings(Claim c, WeeklyStudyPlan plan, long revision,
            List<PlanningEngine.Finding> findings, Instant now) {
        for (var warning : findings) {
            Long taskId = warningTaskId(warning.code(), warning.evidence());
            warnings.save(
                    new PlanWarning(
                            c.owner(),
                            plan.getId(),
                            revision,
                            warning.code(),
                            "WARNING",
                            taskId,
                            null,
                            null,
                            now));
        }
    }

    private void finishPublish(Claim c, TraceContext runId, PlanningRunTerminal receipt, long revision) {
        var now = clock.instant();
        if (c.policy() != null) {
            receipt = receipt.withElapsed(Duration.between(c.policy().acceptedAt(), now).toMillis());
        }
        int finished = runs.finishWithTerminal(
                c.id(), c.token(), "SUCCEEDED", revision, null, receipt, now);
        if (finished != 1) {
            throw new IllegalStateException("Planning claim expired or was lost during publication");
        }
        if (!clock.instant().isBefore(c.deadline())) {
            throw new IllegalStateException("Planning deadline expired during publication");
        }
        traceTerminalAfterCommit(runId, receipt);
        events.publishEvent(new PlanningRunService.View(c.id(), c.week(), "SUCCEEDED", revision, null));
    }

    private void supersedePreviousDraft(Claim c, WeeklyStudyPlan plan) {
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
        finish(c, "FAILED", "GENERATION_FAILED", null, null);
    }

    @Transactional
    public void fail(Claim c, String reason, TraceContext context,
            PlanningRunTerminal usage) {
        finish(c, FAILED, reason, usage, context);
    }

    private void finish(Claim claim, String status, String error,
            PlanningRunTerminal previous, TraceContext context) {
        var now = clock.instant();
        boolean expired = !now.isBefore(claim.deadline());
        if (expired) {
            status = FAILED;
            error = DEADLINE_EXCEEDED;
        }
        var terminal = failureTerminal(claim, status, error, previous, now);
        int updated = expired
                ? runs.expireClaim(claim.id(), claim.token(), terminal, now)
                : runs.finishWithTerminal(claim.id(), claim.token(), status, null, error, terminal, now);
        if (updated == 1) {
            traceTerminalAfterCommit(context, terminal);
            events.publishEvent(new PlanningRunService.View(claim.id(), claim.week(), status, null, error));
        }
    }

    private PlanningRunTerminal failureTerminal(
            Claim claim, String status, String error,
            PlanningRunTerminal previous, Instant now) {
        Long elapsed = claim.policy() == null ? null : Duration.between(claim.policy().acceptedAt(), now).toMillis();
        if (previous == null) {
            return new PlanningRunTerminal(
                    status, error, null, null, null, null, elapsed, null, null, null,
                    null, null, null, null, false);
        }
        return new PlanningRunTerminal(
                status, error, previous.actualStrategy(), null, previous.queueMillis(), previous.computeMillis(),
                elapsed, previous.modelCalls(), previous.repairs(), previous.verifiedCandidates(),
                previous.inputTokens(), previous.outputTokens(), previous.toolCalls(), previous.delegations(),
                previous.usageAvailable());
    }

    private void traceTerminalAfterCommit(TraceContext context,
            PlanningRunTerminal terminal) {
        if (trace == null || !trace.isEnabled()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override public void afterCommit() {
                        try {
                            var target = context == null ? trace.start(null) : context;
                            var values = new HashMap<String, Object>();
                            values.put("outcome", terminal.outcome());
                            values.put("termination", terminal.termination());
                            if (terminal.actualStrategy() != null) {
                                values.put("strategy", terminal.actualStrategy().name());
                            }
                            if (terminal.provenance() != null) {
                                values.put("provenance", terminal.provenance());
                            }
                            values.put("queue_ms", terminal.queueMillis());
                            values.put("compute_ms", terminal.computeMillis());
                            values.put("elapsed_ms", terminal.elapsedMillis());
                            values.put("model_calls", terminal.modelCalls());
                            values.put("repairs", terminal.repairs());
                            values.put("candidates", terminal.verifiedCandidates());
                            values.put("tokens_in", terminal.inputTokens());
                            values.put("tokens_out", terminal.outputTokens());
                            values.put("tool_calls", terminal.toolCalls());
                            values.put("delegations", terminal.delegations());
                            values.put("usage_available", terminal.usageAvailable());
                            trace.record(target, "lifecycle", "completed", values);
                        } catch (RuntimeException ignored) {
                            // Observability must not affect a committed receipt.
                        }
                    }
                });
    }
}
