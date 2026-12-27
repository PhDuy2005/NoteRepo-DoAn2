package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.annotation.PreDestroy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.PlanWarning;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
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
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@Service
public class PlanningWorkerTransactions {
    private static final String FAILED = "FAILED";
    private static final String STALE = "STALE";
    private static final String REPLAN = "REPLAN";
    private static final String CLAIM_LOST = "Planning claim was lost";
    private static final String DESTRUCTIVE_ZERO = "DESTRUCTIVE_ZERO_ALLOCATION";
    private static final String DEADLINE_EXCEEDED = "DEADLINE_EXCEEDED";
    private final ObjectMapper mapper = new ObjectMapper();
    private TraceRecorder trace;
    private final PlanningWorkerTrace workerTrace = new PlanningWorkerTrace();

    @PreDestroy
    public void shutdownExpiryTrace() {
        workerTrace.shutdown();
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setTraceRecorder(TraceRecorder trace) {
        this.trace = trace;
    }

    private final PlanningRunRepository runs;
    private ReplanSignals replanSignals;
    private ReplanIdentity replanIdentity;
    @org.springframework.beans.factory.annotation.Autowired
    public void setReplanIdentity(ReplanIdentity replanIdentity) {
        this.replanIdentity = replanIdentity;
    }
    @org.springframework.beans.factory.annotation.Autowired
    public void setReplanSignals(ReplanSignals replanSignals) {
        this.replanSignals = replanSignals;
    }
    private final WeeklyStudyPlanRepository plans;
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final PlanWarningRepository warnings;
    private final StudySessionRepository logical;
    private final PlanningSnapshotService snapshots;
    private final StudentProfileRepository profiles;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final PlatformTransactionManager transactionManager;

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
            PlatformTransactionManager transactionManager) {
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
        this.transactionManager = transactionManager;
    }

    public record Claim(
            long id, long owner, LocalDate week, String token, Instant deadline,
            PlanningRunPolicy policy, Instant claimedAt, String traceCorrelationId) {
        public Claim(long id, long owner, LocalDate week, String token, Instant deadline,
                PlanningRunPolicy policy, Instant claimedAt) {
            this(id, owner, week, token, deadline, policy, claimedAt, null);
        }
        public Claim(long id, long owner, LocalDate week, String token, Instant deadline) {
            this(id, owner, week, token, deadline, null, null, null);
        }
    }

    public record Captured(PlanningSnapshotService.Result inputs, Long draft, List<ReplanSignals.Signal> signals,
            String mode, List<PlanSession> baseRows) {
        public Captured(PlanningSnapshotService.Result inputs, Long draft) {
            this(inputs, draft, List.of(), "GENERATE", List.of());
        }
    }

    @Transactional(timeout = 1)
    public void recordProgress(Claim claim, PlanningRunProgress progress) {
        int updated = runs.updateProgress(
                claim.id(), claim.owner(), claim.token(), progress.seq(), progress, clock.instant());
        if (updated == 1) {
            events.publishEvent(new PlanningRunService.View(
                    claim.id(), claim.week(), "RUNNING", null, null, progress));
        }
    }

    @Transactional
    public Claim claim() {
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
                        run.getDeadlineAt(), run.getPolicy(), now, run.getTraceCorrelationId());
            }
        }
        return null;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5)
    public void expireDueRuns() {
        var now = clock.instant();
        for (var expired : runs.lockExpiredBatch(now)) {
            var accepted = expired.getCreatedAt();
            long elapsed = Duration.between(accepted, now).toMillis();
            boolean queued = expired.getClaimedAt() == null;
            Integer knownCount = queued ? 0 : null;
            var requested = requestedStrategy(expired.getPolicy());
            Integer knownTools = requested == PlanningStrategyType.SINGLE_AGENT ? knownCount : Integer.valueOf(0);
            var terminal = new PlanningRunTerminal(FAILED, DEADLINE_EXCEEDED, null, null,
                    queued ? elapsed : Duration.between(accepted, expired.getClaimedAt()).toMillis(),
                    queued ? 0L : null, elapsed, knownCount, knownCount, knownCount, null, null,
                    knownTools, 0, queued, knownCount);
            if (expired.getProgress() != null) {
                terminal = terminal.withProgress(expired.getProgress().terminal(false, false));
            }
            if (runs.expireOne(expired.getId(), terminal, now) == 1) {
                traceTerminalAfterCommit(null, expired.getTraceCorrelationId(), requested, terminal, true);
                events.publishEvent(new PlanningRunService.View(expired.getId(), expired.getWeekStart(),
                        FAILED, null, DEADLINE_EXCEEDED));
            }
        }
    }

    @Transactional
    public Captured capture(Claim c) {
        var profile = profiles.findByOwnerForUpdate(c.owner()).orElseThrow();
        var run = runs.findByOwnerIdAndId(c.owner(), c.id()).orElseThrow();
        var plan = plans.findByOwnerIdAndWeekStart(c.owner(), c.week());
        var base = plan.map(WeeklyStudyPlan::getActiveRevisionId).orElse(null);
        var freshnessFailure = PlanningRunFreshness.failure(run, profile, c.week(), base, clock);
        if (freshnessFailure != null) {
            finish(c, STALE, freshnessFailure, null, null);
            return null;
        }
        var snapshot = snapshots.assemble(c.owner(), c.week());
        var draft =
                plans.findByOwnerIdAndWeekStart(c.owner(), c.week())
                        .map(WeeklyStudyPlan::getDraftRevisionId)
                        .orElse(null);
        var signals = REPLAN.equals(run.getMode()) && replanSignals != null
                ? replanSignals.capture(c.owner(), c.week(), plan.orElseThrow().getId(),
                    java.time.ZoneId.of(profile.getTimezone()), clock.instant()) : List.<ReplanSignals.Signal>of();
        var baseRows = REPLAN.equals(run.getMode())
                ? sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                        c.owner(), plan.orElseThrow().getId(), base) : List.<PlanSession>of();
        return new Captured(snapshot, draft, signals, run.getMode(), baseRows);
    }

    boolean preflightReplan(Claim claim, Captured captured, PlanningExecutionContext context,
            java.util.function.Supplier<PlanningRunTerminal> terminal) throws InterruptedException {
        return new ReplanPreflightCoordinator(this, profiles, runs, plans, clock, transactionManager)
                .preflightReplan(claim, captured, context, terminal);
    }

    private void recordValidation(TraceContext runId, PlanningEngine.Result validation, long started) {
        if (trace != null && runId != null) {
            trace.recordVerifier(runId, validation.valid(), validation.violations(),
                    Map.of("role", "verifier", "duration_ms", (System.nanoTime() - started) / 1000000,
                            "decision", validation.valid() ? "accepted_by_validator" : "rejected_by_validator"));
        }
    }

    public void publish(Claim c, Captured captured, PlanningProvider.Result result) {
        publish(c, captured, result, null, null);
    }

    public void publish(Claim c, Captured captured, PlanningProvider.Result result, TraceContext runId,
            PlanningRunTerminal terminal) {
        var remaining = Duration.between(clock.instant(), c.deadline());
        var transaction = new TransactionTemplate(transactionManager);
        if (remaining.isNegative() || remaining.isZero()) {
            transaction.executeWithoutResult(status -> fail(c, DEADLINE_EXCEEDED, runId, terminal));
            return;
        }
        transaction.setTimeout((int) Math.min(60, Math.max(1, remaining.toSeconds() + 1)));
        try {
            transaction.executeWithoutResult(status -> publishInTransaction(c, captured, result, runId, terminal));
        } catch (ReplanWindowClosed ignored) {
            new TransactionTemplate(transactionManager).executeWithoutResult(
                    status -> finish(c, STALE, "REPLAN_WINDOW_CLOSED", terminal, runId));
        }
    }

    static final class ReplanWindowClosed extends RuntimeException { }
    static final class PublicationDeadlineExceeded extends IllegalStateException { }

    private void publishInTransaction(Claim c, Captured captured, PlanningProvider.Result result, TraceContext runId,
            PlanningRunTerminal terminal) {
        if (!clock.instant().isBefore(c.deadline())) {
            fail(c, DEADLINE_EXCEEDED, runId, terminal);
            return;
        }
        var profile = profiles.findByOwnerForUpdate(c.owner()).orElseThrow();
        var run = runs.findByOwnerIdAndId(c.owner(), c.id()).orElseThrow();
        PlanningRunFreshness.guardCommit(run, profile, c.week(), c.deadline(), clock);
        var before = plans.findByOwnerIdAndWeekStart(c.owner(), c.week());
        var currentBase = before.map(WeeklyStudyPlan::getActiveRevisionId).orElse(null);
        var freshnessFailure = PlanningRunFreshness.failure(run, profile, c.week(), currentBase, clock);
        if (freshnessFailure != null) {
            finish(c, STALE, freshnessFailure, terminal, runId);
            return;
        }
        var live = snapshots.assemble(c.owner(), c.week());
        var existing = plans.findByOwnerIdAndWeekStart(c.owner(), c.week());
        var draft = existing.map(WeeklyStudyPlan::getDraftRevisionId).orElse(null);
        if (PlanningRunFreshness.stale(live, captured, draft)) {
            finish(c, STALE, "STALE_PLAN", terminal, runId);
            return;
        }
        long verifyStarted = System.nanoTime();
        var validation = PlanningEngine.validate(live.snapshot(), result.allocations());
        recordValidation(runId, validation, verifyStarted);
        if (!validation.valid()) {
            ReplanPublishDecision.finishInvalid(this, c, captured, result, runId, terminal, run, live, validation);
            return;
        }
        var now = clock.instant();
        if (REPLAN.equals(run.getMode())) {
            publishReplan(c, captured, result, runId, terminal, run, live, existing.orElseThrow(), validation, now);
            return;
        }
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

    private void publishReplan(Claim c, Captured captured, PlanningProvider.Result result, TraceContext traceContext,
            PlanningRunTerminal terminal, com.uit.se.doan2.edumate.planning.domain.PlanningRun run,
            PlanningSnapshotService.Result live, WeeklyStudyPlan plan, PlanningEngine.Result validation, Instant now) {
        var snapshot = live.snapshot();
        var base = sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                c.owner(), plan.getId(), run.getAcceptedBaseRevisionId());
        var origins = new ReplanBaseValidation(replanIdentity).validate(c.owner(), captured.baseRows(), base);
        var decision = ReplanPublishDecision.evaluate(base, snapshot, result, validation,
                row -> origins.get(row.getLogicalSessionId()));
        run.recordReplanResult(decision.outcome(), decision.warnings());
        if (DESTRUCTIVE_ZERO.equals(decision.outcome()) || "EMPTY_DRAFT".equals(decision.outcome())) {
            if (!finish(c, FAILED, decision.outcome(), terminal, traceContext)) {
                throw new IllegalStateException(CLAIM_LOST);
            }
            return;
        }
        if ("NO_CHANGE".equals(decision.outcome())) {
            finishReplanWithoutDraft(c, traceContext, terminal, "SUCCEEDED", null);
            return;
        }
        var receipt = terminal == null ? new PlanningRunTerminal("SUCCESS", "COMPLETED", null, result.provenance(),
                null, null, null, null, null, null, null, null, null, null, false) : terminal;
        supersedePreviousDraft(c, plan);
        var summary = PlanningSummary.build(snapshot, validation, result, receipt.outcome(), c.policy());
        long revision = revisions.saveAndFlush(PlanRevision.draft(
                c.owner(), plan.getId(), plan.reserveRevisionNumber(now),
                REPLAN, live.baseActiveRevisionId(), live.inputVersion(),
                snapshot.cutoff().atZone(snapshot.zone()).toInstant(),
                now, mapper.writeValueAsString(summary), snapshot.rulesVersion(), snapshot.zone().getId())).getId();
        var draft = replanIdentity.normalize(c.owner(), plan.getId(), revision, snapshot,
                result.allocations(), result.provenance(), base, now, live.originalDeadlines());
        ReplanBaseValidation.verifyDraft(live, base, origins, draft);
        sessions.saveAll(draft);
        storeWarnings(c, plan, revision, validation.warnings(), now);
        replanSignals.persist(c.id(), captured.signals());
        plan.publishDraft(revision, now);
        plans.flush();
        finishPublish(c, traceContext, receipt, revision);
    }

    void finishReplanWithoutDraft(Claim c, TraceContext context, PlanningRunTerminal previous,
            String status, String error) {
        var now = clock.instant();
        var receipt = previous == null ? new PlanningRunTerminal("SUCCESS", "COMPLETED", null, null,
                null, null, null, null, null, null, null, null, null, null, false) : previous;
        if (runs.finishWithTerminal(c.id(), c.token(), status, null, error, receipt, now) != 1) {
            throw new IllegalStateException("Planning claim expired or was lost");
        }
        traceTerminalAfterCommit(context, c.traceCorrelationId(), requestedStrategy(c.policy()), receipt, false);
        events.publishEvent(new PlanningRunService.View(c.id(), c.week(), status, null, error));
    }

    private long storeDraft(Claim c, PlanningSnapshotService.Result live, WeeklyStudyPlan plan,
            PlanningEngine.Result validation, PlanningProvider.Result result, PlanningRunTerminal receipt,
            Instant now) {
        supersedePreviousDraft(c, plan);
        var snapshot = live.snapshot();
        var summary = PlanningSummary.build(snapshot, validation, result, receipt.outcome(), c.policy());
        long revision = revisions.saveAndFlush(PlanRevision.draft(c.owner(), plan.getId(),
                plan.reserveRevisionNumber(now), "GENERATE", live.baseActiveRevisionId(), live.inputVersion(),
                snapshot.cutoff().atZone(snapshot.zone()).toInstant(), now, mapper.writeValueAsString(summary),
                snapshot.rulesVersion(), snapshot.zone().getId())).getId();
        storeSessions(c, live, plan, revision, result, now);
        storeWarnings(c, plan, revision, validation.warnings(), now);
        plan.publishDraft(revision, now);
        // Flush every draft write before the final deadline and claim CAS.
        plans.flush();
        return revision;
    }

    private void storeSessions(Claim c, PlanningSnapshotService.Result live, WeeklyStudyPlan plan, long revision,
            PlanningProvider.Result result, Instant now) {
        var snapshot = live.snapshot();
        var active = snapshot.protectedAllocations().isEmpty() || plan.getActiveRevisionId() == null
                ? List.<PlanSession>of() : sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(
                        c.owner(), plan.getId(), plan.getActiveRevisionId());
        for (var a : result.allocations()) {
            var start = a.start().atZone(snapshot.zone()).toInstant();
            var end = a.end().atZone(snapshot.zone()).toInstant();
            boolean protectedAllocation = snapshot.protectedAllocations().contains(a);
            if (protectedAllocation) {
                var original = active.stream().filter(row -> row.getPlanId().equals(plan.getId())
                        && row.getLogicalSessionId().equals(a.id()) && row.getTaskId().equals(a.taskId())
                        && java.time.LocalDateTime.ofInstant(row.getStartAt(), snapshot.zone()).equals(a.start())
                        && java.time.LocalDateTime.ofInstant(row.getEndAt(), snapshot.zone()).equals(a.end())
                        && row.isPinned() == a.pinned()).toList();
                if (original.size() != 1) {
                    throw new IllegalStateException("Protected allocation mismatch");
                }
                sessions.save(replanIdentity.copyProtected(
                        c.owner(), plan.getId(), revision, original.getFirst(), now));
                continue;
            }
            long sessionId = logical.saveAndFlush(new StudySession(c.owner(), plan.getId(), now)).getId();
            sessions.save(new PlanSession(c.owner(), plan.getId(), revision, sessionId, a.taskId(), start, end,
                    a.pinned(), result.provenance(), ReasonFactsWriter.create("GENERATE", result.provenance(),
                            revision, sessionId, a.taskId(), start, end, live.originalDeadlines().get(a.taskId()),
                            snapshot.zone(), snapshot.preferredPeriod()), null, now));
        }
    }

    private void storeWarnings(Claim c, WeeklyStudyPlan plan, long revision,
            List<PlanningEngine.Finding> findings, Instant now) {
        for (var warning : findings) {
            Long taskId = PlanningWarningTask.warningTaskId(warning.code(), warning.evidence());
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
        if (receipt.progress() != null) {
            receipt = receipt.withProgress(receipt.progress().terminal(true, "FALLBACK".equals(receipt.outcome())));
        }
        int finished = runs.finishWithTerminal(
                c.id(), c.token(), "SUCCEEDED", revision, null, receipt, now);
        if (finished != 1) {
            throw new IllegalStateException("Planning claim expired or was lost during publication");
        }
        if (!clock.instant().isBefore(c.deadline())) {
            throw new IllegalStateException("Planning deadline expired during publication");
        }
        traceTerminalAfterCommit(runId, c.traceCorrelationId(), requestedStrategy(c.policy()), receipt, false);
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

    @Transactional
    public void fail(Claim c) {
        finish(c, "FAILED", "GENERATION_FAILED", null, null);
    }

    @Transactional
    public void fail(Claim c, String reason, TraceContext context,
            PlanningRunTerminal usage) {
        finish(c, FAILED, reason, usage, context);
    }

    boolean finish(Claim claim, String status, String error,
            PlanningRunTerminal previous, TraceContext context) {
        var now = clock.instant();
        boolean expired = !now.isBefore(claim.deadline());
        if (expired) {
            status = FAILED;
            error = DEADLINE_EXCEEDED;
        }
        var terminal = PlanningRunTerminalFactory.failureTerminal(claim, status, error, previous, now);
        int updated = expired
                ? runs.expireClaim(claim.id(), claim.token(), terminal, now)
                : runs.finishWithTerminal(claim.id(), claim.token(), status, null, error, terminal, now);
        if (updated == 1) {
            traceTerminalAfterCommit(context, claim.traceCorrelationId(), requestedStrategy(claim.policy()),
                    terminal, false);
            events.publishEvent(new PlanningRunService.View(claim.id(), claim.week(), status, null, error));
        }
        return updated == 1;
    }

    private static PlanningStrategyType requestedStrategy(PlanningRunPolicy policy) {
        return policy == null ? null : policy.strategy();
    }

    private void traceTerminalAfterCommit(TraceContext context, String correlationId,
            PlanningStrategyType requested, PlanningRunTerminal terminal, boolean expiry) {
        workerTrace.traceTerminalAfterCommit(trace, context, correlationId, requested, terminal, expiry);
    }
}
