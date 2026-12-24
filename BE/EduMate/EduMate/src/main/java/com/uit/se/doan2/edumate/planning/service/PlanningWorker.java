package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Phase;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Claim;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

@Component
@ConditionalOnProperty(name = "edumate.planning.worker-enabled", havingValue = "true", matchIfMissing = true)
@EnableScheduling
public class PlanningWorker {
    private static final Logger LOG = LoggerFactory.getLogger(PlanningWorker.class);
    private static final String POLICY_UNAVAILABLE = "POLICY_UNAVAILABLE";
    private static final String COMPUTE_DEADLINE = "COMPUTE_DEADLINE_EXCEEDED";
    private static final String EXECUTION_DEADLINE = "DEADLINE_EXCEEDED";
    private static final String GENERATION_FAILED = "GENERATION_FAILED";
    private static final String COMPUTE_INTERRUPTED = "COMPUTE_INTERRUPTED";

    private record Computation(PlanningEngine.Result result, String termination) { }

    private record Decision(PlanningEngine.Result result, PlanningStrategy actual, String outcome,
            String termination) { }

    private final PlanningWorkerTransactions transactions;
    private final PlanningProvider provider;
    private final Clock clock;
    private final List<PlanningStrategy> strategies;
    private final TraceRecorder recorder;
    private final ExecutorService progressWrites = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(64),
            Thread.ofPlatform().name("planning-progress").daemon().factory(),
            new ThreadPoolExecutor.DiscardOldestPolicy());
    // A stalled transport occupies at most one thread, without a queue of pending model calls.
    private final ExecutorService compute = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new SynchronousQueue<>(),
            runnable -> {
                Thread thread = new Thread(runnable, "planning-provider");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    public PlanningWorker(PlanningWorkerTransactions transactions, PlanningProvider provider, Clock clock,
            List<PlanningStrategy> strategies, TraceRecorder recorder) {
        this.transactions = transactions;
        this.provider = provider;
        this.clock = clock;
        this.strategies = List.copyOf(strategies);
        this.recorder = recorder;
    }

    @PreDestroy
    public void shutdown() {
        compute.shutdownNow();
        progressWrites.shutdownNow();
    }

    @Scheduled(fixedDelayString = "${edumate.planning.poll-delay-ms:500}")
    public void poll() {
        Claim claim = transactions.claim();
        if (claim == null) {
            return;
        }
        var policy = claim.policy();
        var strategy = policy == null ? null
                : strategies.stream().filter(item -> item.type() == policy.strategy()).findFirst().orElse(null);
        TraceContext trace = startTrace(claim);
        if (strategy == null || !provider.policyAvailable(policy)) {
            transactions.fail(claim, POLICY_UNAVAILABLE, trace, null);
            return;
        }
        var progress = new PlanningProgressTracker(snapshot ->
                progressWrites.execute(() -> storeProgress(claim, snapshot)));
        var context = new PlanningExecutionContext(policy, trace, clock, progress);
        execute(claim, strategy, context, progress);
    }

    private void storeProgress(Claim claim, PlanningRunProgress progress) {
        try {
            transactions.recordProgress(claim, progress);
        } catch (RuntimeException failure) {
            LOG.debug("Planning progress write failed runId={} type={}",
                    claim.id(), failure.getClass().getSimpleName());
        }
    }

    @Scheduled(fixedDelayString = "${edumate.planning.poll-delay-ms:500}",
            scheduler = "planningDeadlineScheduler")
    public void expireDueRuns() {
        transactions.expireDueRuns();
    }

    private TraceContext startTrace(Claim claim) {
        if (!recorder.isEnabled() || claim.policy() == null) {
            return null;
        }
        var policy = claim.policy();
        var trace = recorder.startForPlanning(
                new TraceVersions(policy.promptVersion(), policy.rulesVersion(), policy.model()),
                claim.traceCorrelationId());
        LOG.info("Planning trace started runId={} traceId={}", claim.id(), trace.id());
        recorder.record(trace, "lifecycle", "started", Map.of("strategy", policy.strategy().name()));
        return trace;
    }

    private void execute(Claim claim, PlanningStrategy strategy, PlanningExecutionContext context,
            PlanningProgressTracker progress) {
        if (!clock.instant().isBefore(claim.deadline())) {
            transactions.fail(claim, EXECUTION_DEADLINE, context.traceContext(), null);
            return;
        }
        try {
            progress.phase(Phase.PREPARE, false);
            var capture = transactions.capture(claim);
            if (capture == null) {
                return;
            }
            if (!claim.policy().rulesVersion().equals(capture.inputs().snapshot().rulesVersion())) {
                transactions.fail(claim, POLICY_UNAVAILABLE, context.traceContext(), null);
                return;
            }
            if (transactions.preflightReplan(claim, capture, context,
                    () -> terminal(claim, context, null, null, "SUCCESS", "COMPLETED"))) {
                return;
            }
            complete(claim, strategy, context, capture, progress);
        } catch (InterruptedException interrupted) {
            context.close();
            try {
                fail(claim, context, context.started() ? strategy.type() : null, COMPUTE_INTERRUPTED);
            } finally {
                Thread.currentThread().interrupt();
            }
        } catch (RuntimeException failure) {
            context.close();
            fail(claim, context, context.started() ? strategy.type() : null, GENERATION_FAILED);
        }
    }

    private void complete(Claim claim, PlanningStrategy strategy, PlanningExecutionContext context,
            PlanningWorkerTransactions.Captured capture, PlanningProgressTracker progress)
            throws InterruptedException {
        var snapshot = capture.inputs().snapshot();
        var computation = compute(strategy, snapshot, context, progress);
        var attempted = context.started() ? strategy.type() : null;
        if (!clock.instant().isBefore(claim.deadline())) {
            fail(claim, context, attempted, EXECUTION_DEADLINE);
            return;
        }
        progress.checking(computation.result() != null || context.submittedCandidate() != null
                || !context.candidates().isEmpty());
        var decision = decide(strategy, computation, snapshot, context, progress);
        if (decision.result() == null || !decision.result().valid()) {
            var actual = decision.actual() == null ? attempted : decision.actual().type();
            fail(claim, context, actual, decision.termination());
            return;
        }
        var proposal = new PlanningProvider.Result(decision.result().allocations(), decision.actual().provenance(),
                decision.actual().usesModel() ? claim.policy().model() : null,
                "FALLBACK".equals(decision.outcome()) ? decision.termination() : null);
        progress.phase(Phase.SAVE, "FALLBACK".equals(decision.outcome()));
        var metadata = terminal(claim, context, decision.actual().type(), decision.actual().provenance(),
                decision.outcome(), decision.termination());
        try {
            transactions.publish(claim, capture, proposal, context.traceContext(), metadata);
        } catch (RuntimeException failure) {
            transactions.fail(claim, GENERATION_FAILED, context.traceContext(), metadata);
        }
    }

    private Computation compute(PlanningStrategy strategy, PlanningSnapshot snapshot, PlanningExecutionContext context,
            PlanningProgressTracker progress)
            throws InterruptedException {
        if (!context.computeOpen()) {
            context.close();
            return new Computation(null, COMPUTE_DEADLINE);
        }
        Future<PlanningEngine.Result> future = null;
        try {
            future = compute.submit(() -> {
                if (!context.tryStartStrategy()) {
                    return null;
                }
                progress.phase(Phase.BUILD, false);
                var result = strategy.execute(snapshot, context);
                if (strategy.type() == PlanningStrategyType.SINGLE_AGENT
                        || strategy.type() == PlanningStrategyType.MULTI_AGENT) {
                    result = context.submittedCandidate();
                }
                return context.computeOpen() ? result : null;
            });
            long remaining = Math.max(0, Duration.between(clock.instant(), context.computeDeadline()).toNanos());
            var candidate = future.get(remaining, TimeUnit.NANOSECONDS);
            return new Computation(candidate, candidate == null ? computeFailure(strategy, context) : "COMPLETED");
        } catch (TimeoutException timeout) {
            return new Computation(null, computeTimeout(strategy, context));
        } catch (ExecutionException failure) {
            return new Computation(null, computeFailure(strategy, context));
        } catch (RejectedExecutionException busy) {
            return new Computation(null, "COMPUTE_BUSY");
        } finally {
            context.close();
            if (future != null && !future.isDone()) {
                future.cancel(true);
            }
        }
    }

    private static String computeFailure(PlanningStrategy strategy, PlanningExecutionContext context) {
        if (!context.computeOpen()) {
            return computeTimeout(strategy, context);
        }
        var reason = context.stopReason();
        return reason == null ? strategy.failureReason() : reason;
    }

    private static String computeTimeout(PlanningStrategy strategy, PlanningExecutionContext context) {
        var recorded = strategy.type() == PlanningStrategyType.MULTI_AGENT ? context.stopReason() : null;
        return recorded == null ? COMPUTE_DEADLINE : recorded;
    }

    private Decision decide(PlanningStrategy requested, Computation computation, PlanningSnapshot snapshot,
            PlanningExecutionContext context, PlanningProgressTracker progress) {
        // A pre-cutoff submit records the exact selection before any trailing trace I/O or Future cancellation.
        var result = requested.type() == PlanningStrategyType.SINGLE_AGENT
                || requested.type() == PlanningStrategyType.MULTI_AGENT
                ? context.submittedCandidate() : computation.result();
        if (result != null && result.valid()) {
            return new Decision(result, requested, "SUCCESS", "COMPLETED");
        }
        var candidates = context.candidates();
        if (!candidates.isEmpty()) {
            var best = candidates.stream().reduce((first, next) ->
                    PlanningEngine.comparePriority(snapshot, next, first) > 0 ? next : first).orElseThrow();
            return new Decision(best, requested, "PARTIAL", computation.termination());
        }
        return fallbackDecision(requested, computation, snapshot, context, progress);
    }

    private Decision fallbackDecision(PlanningStrategy requested, Computation computation, PlanningSnapshot snapshot,
            PlanningExecutionContext context, PlanningProgressTracker progress) {
        if (!requested.fallbackOnFailure()) {
            return new Decision(null, null, "FAILED", computation.termination());
        }
        var fallbackStrategy = strategies.stream()
                .filter(item -> item.type() == PlanningStrategyType.DETERMINISTIC).findFirst().orElse(null);
        if (fallbackStrategy == null) {
            return new Decision(null, null, "FAILED", "POLICY_UNAVAILABLE");
        }
        if (!context.tryStartFallback()) {
            return new Decision(null, null, "FAILED", EXECUTION_DEADLINE);
        }
        progress.phase(Phase.BUILD, true);
        var fallback = provider.fallback(snapshot, context.traceContext());
        return new Decision(fallback, fallbackStrategy, "FALLBACK",
                fallback.valid() ? computation.termination() : "PLAN_INVALID");
    }

    private void fail(Claim claim, PlanningExecutionContext context, PlanningStrategyType actual, String reason) {
        transactions.fail(claim, reason, context.traceContext(),
                terminal(claim, context, actual, null, "FAILED", reason));
    }

    private PlanningRunTerminal terminal(Claim claim, PlanningExecutionContext context, PlanningStrategyType actual,
            String provenance, String outcome, String reason) {
        Instant now = clock.instant();
        return new PlanningRunTerminal(outcome, reason, actual, provenance,
                Duration.between(claim.policy().acceptedAt(), claim.claimedAt()).toMillis(),
                Duration.between(claim.claimedAt(), now).toMillis(),
                Duration.between(claim.policy().acceptedAt(), now).toMillis(),
                context.modelCalls(), context.repairs(), context.verifiedCandidates(),
                context.inputTokens(), context.outputTokens(), context.toolCalls(), context.delegations(),
                context.usageAvailable(), context.generationAttempts(), context.getProgress().seal());
    }
}
