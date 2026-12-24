package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun.ReplanWarning;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Captured;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Claim;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.PublicationDeadlineExceeded;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.ReplanWindowClosed;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

final class ReplanPreflightCoordinator {
    private record Outcome(String code, List<ReplanWarning> warnings, boolean failure) { }
    private static final class SessionBoundaryCrossed extends RuntimeException { }

    private final PlanningWorkerTransactions worker;
    private final StudentProfileRepository profiles;
    private final PlanningRunRepository runs;
    private final WeeklyStudyPlanRepository plans;
    private final Clock clock;
    private final PlatformTransactionManager transactionManager;

    ReplanPreflightCoordinator(PlanningWorkerTransactions worker, StudentProfileRepository profiles,
            PlanningRunRepository runs, WeeklyStudyPlanRepository plans, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.worker = worker;
        this.profiles = profiles;
        this.runs = runs;
        this.plans = plans;
        this.clock = clock;
        this.transactionManager = transactionManager;
    }

    /** Compute preflight outside the capture and publication transactions. */
    boolean preflightReplan(Claim claim, Captured captured, PlanningExecutionContext context,
            Supplier<PlanningRunTerminal> metadata) throws InterruptedException {
        if (!"REPLAN".equals(captured.mode())) {
            return false;
        }
        checkInterruption();
        if (!context.computeOpen()) {
            return false;
        }
        var outcome = determineOutcome(captured, context);
        checkInterruption();
        return outcome != null && persist(claim, captured, context, metadata, outcome);
    }

    private static Outcome determineOutcome(Captured captured, PlanningExecutionContext context) {
        var snapshot = captured.inputs().snapshot();
        var pinnedConflicts = ReplanPreflight.pinnedConflicts(snapshot);
        if (!pinnedConflicts.isEmpty()) {
            return new Outcome("PINNED_CONFLICT", pinnedConflicts, true);
        }
        var decision = ReplanPreflight.evaluate(snapshot,
                () -> !Thread.currentThread().isInterrupted() && context.computeOpen());
        if (decision == ReplanPreflight.Result.DEMAND || decision == ReplanPreflight.Result.UNKNOWN) {
            return null;
        }
        var warnings = ReplanPreflight.warnings(snapshot, decision);
        var protectedIds = snapshot.protectedAllocations().stream().map(PlanningSnapshot.Allocation::id)
                .collect(Collectors.toSet());
        boolean removesEditable = captured.baseRows().stream()
                .anyMatch(row -> !protectedIds.contains(row.getLogicalSessionId()));
        if (removesEditable) {
            return new Outcome("DESTRUCTIVE_ZERO_ALLOCATION", warnings, true);
        }
        String outcome = decision == ReplanPreflight.Result.NO_DEMAND ? "NO_ELIGIBLE_DEMAND" : "NO_CAPACITY";
        return new Outcome(outcome, warnings, false);
    }

    private boolean persist(Claim claim, Captured captured, PlanningExecutionContext context,
            Supplier<PlanningRunTerminal> metadata, Outcome outcome)
            throws InterruptedException {
        checkInterruption();
        if (!context.computeOpen()) {
            return false;
        }
        var terminal = metadata.get();
        var trace = context.traceContext();
        var transaction = new TransactionTemplate(transactionManager);
        var nextSessionBoundary = captured.baseRows().stream()
                .flatMap(row -> java.util.stream.Stream.of(row.getStartAt(), row.getEndAt()))
                .filter(boundary -> boundary.isAfter(captured.inputs().capturedAt()))
                .min(Instant::compareTo).orElse(null);
        var remaining = Duration.between(clock.instant(), claim.deadline());
        transaction.setTimeout((int) Math.min(60, Math.max(1, remaining.toSeconds() + 1)));
        try {
            transaction.executeWithoutResult(status ->
                    persistInTransaction(claim, captured, terminal, trace, outcome, nextSessionBoundary));
        } catch (ReplanWindowClosed | SessionBoundaryCrossed stale) {
            String error = stale instanceof ReplanWindowClosed ? "REPLAN_WINDOW_CLOSED" : "STALE_PLAN";
            new TransactionTemplate(transactionManager).executeWithoutResult(
                    status -> worker.finish(claim, "STALE", error, terminal, trace));
        } catch (PublicationDeadlineExceeded ignored) {
            worker.fail(claim, "DEADLINE_EXCEEDED", trace, terminal);
        } catch (RuntimeException failure) {
            if (clock.instant().isBefore(claim.deadline())) {
                throw failure;
            }
            worker.fail(claim, "DEADLINE_EXCEEDED", trace, terminal);
        }
        return true;
    }

    private void persistInTransaction(Claim claim, Captured captured, PlanningRunTerminal terminal,
            TraceContext trace, Outcome outcome, Instant nextSessionBoundary) {
        var profile = profiles.findByOwnerForUpdate(claim.owner()).orElseThrow();
        var plan = plans.findByOwnerIdAndWeekStart(claim.owner(), claim.week()).orElseThrow();
        // Lock before dirtying REPLAN fields: the flush preceding terminal CAS must not overwrite a new claim.
        var run = runs.findByOwnerIdAndIdForUpdate(claim.owner(), claim.id()).orElseThrow();
        var now = clock.instant();
        if (!now.isBefore(claim.deadline())) {
            throw new PublicationDeadlineExceeded();
        }
        if (!ownsClaim(claim, run, now)) {
            return;
        }
        var failure = PlanningRunFreshness.failure(run, profile, claim.week(), plan.getActiveRevisionId(), clock);
        if (failure == null && (profile.getInputVersion() != captured.inputs().inputVersion()
                || !Objects.equals(plan.getDraftRevisionId(), captured.draft()))) {
            failure = "STALE_PLAN";
        }
        if (failure != null) {
            PlanningRunFreshness.guardDeadline(claim.deadline(), clock);
            worker.finish(claim, "STALE", failure, terminal, trace);
            return;
        }
        checkSessionBoundary(nextSessionBoundary, clock.instant());
        PlanningRunFreshness.guardCommit(run, profile, claim.week(), claim.deadline(), clock,
                () -> checkSessionBoundary(nextSessionBoundary, clock.instant()));
        run.recordReplanResult(outcome.code(), outcome.warnings());
        finishOutcome(claim, terminal, trace, outcome);
    }

    private static void checkSessionBoundary(Instant boundary, Instant now) {
        if (boundary != null && !now.isBefore(boundary)) {
            throw new SessionBoundaryCrossed();
        }
    }

    private void finishOutcome(Claim claim, PlanningRunTerminal terminal, TraceContext trace, Outcome outcome) {
        if (outcome.failure()) {
            if (!worker.finish(claim, "FAILED", outcome.code(), terminal, trace)) {
                throw new IllegalStateException("Planning claim was lost");
            }
            return;
        }
        var receipt = terminal.withElapsed(Duration.between(claim.policy().acceptedAt(), clock.instant()).toMillis());
        if (receipt.progress() != null) {
            receipt = receipt.withProgress(receipt.progress().terminal(true, false));
        }
        worker.finishReplanWithoutDraft(claim, trace, receipt, "SUCCEEDED", null);
    }

    private static boolean ownsClaim(Claim claim, PlanningRun run, Instant now) {
        return "RUNNING".equals(run.getStatus()) && Objects.equals(claim.token(), run.getClaimToken())
                && run.getLeaseUntil() != null && now.isBefore(run.getLeaseUntil());
    }

    private static void checkInterruption() throws InterruptedException {
        if (Thread.interrupted()) {
            throw new InterruptedException("REPLAN preflight interrupted");
        }
    }
}
