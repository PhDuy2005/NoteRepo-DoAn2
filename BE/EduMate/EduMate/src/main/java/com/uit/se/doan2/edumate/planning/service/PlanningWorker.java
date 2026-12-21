package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
        var context = new PlanningExecutionContext(policy.computeDeadline(), trace, clock, policy.repairCap());
        execute(claim, strategy, context);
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

    private void execute(Claim claim, PlanningStrategy strategy, PlanningExecutionContext context) {
        if (!clock.instant().isBefore(claim.deadline())) {
            transactions.fail(claim, EXECUTION_DEADLINE, context.traceContext(), null);
            return;
        }
        try {
            var capture = transactions.capture(claim);
            if (!claim.policy().rulesVersion().equals(capture.inputs().snapshot().rulesVersion())) {
                transactions.fail(claim, POLICY_UNAVAILABLE, context.traceContext(), null);
                return;
            }
            complete(claim, strategy, context, capture);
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
            PlanningWorkerTransactions.Captured capture) throws InterruptedException {
        var snapshot = capture.inputs().snapshot();
        var computation = compute(strategy, snapshot, context);
        var attempted = context.started() ? strategy.type() : null;
        if (!clock.instant().isBefore(claim.deadline())) {
            fail(claim, context, attempted, EXECUTION_DEADLINE);
            return;
        }
        var decision = decide(strategy, computation, snapshot, context.candidates(), context.traceContext());
        if (decision.result() == null || !decision.result().valid()) {
            var actual = decision.actual() == null ? attempted : decision.actual().type();
            fail(claim, context, actual, decision.termination());
            return;
        }
        var metadata = terminal(claim, context, decision.actual().type(), decision.actual().provenance(),
                decision.outcome(), decision.termination());
        var proposal = new PlanningProvider.Result(decision.result().allocations(), decision.actual().provenance(),
                decision.actual().usesModel() ? claim.policy().model() : null,
                "FALLBACK".equals(decision.outcome()) ? decision.termination() : null);
        try {
            transactions.publish(claim, capture, proposal, context.traceContext(), metadata);
        } catch (RuntimeException failure) {
            transactions.fail(claim, GENERATION_FAILED, context.traceContext(), metadata);
        }
    }

    private Computation compute(PlanningStrategy strategy, PlanningSnapshot snapshot, PlanningExecutionContext context)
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
                var result = strategy.execute(snapshot, context);
                return context.computeOpen() ? result : null;
            });
            long remaining = Math.max(0, Duration.between(clock.instant(), context.computeDeadline()).toNanos());
            var candidate = future.get(remaining, TimeUnit.NANOSECONDS);
            return new Computation(candidate, candidate == null ? COMPUTE_DEADLINE : "COMPLETED");
        } catch (TimeoutException timeout) {
            return new Computation(null, COMPUTE_DEADLINE);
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
            return COMPUTE_DEADLINE;
        }
        return strategy.failureReason();
    }

    private Decision decide(PlanningStrategy requested, Computation computation, PlanningSnapshot snapshot,
            List<PlanningEngine.Result> candidates, TraceContext trace) {
        if (computation.result() != null && computation.result().valid()) {
            return new Decision(computation.result(), requested, "SUCCESS", computation.termination());
        }
        if (!candidates.isEmpty()) {
            var best = candidates.stream().reduce((first, next) ->
                    PlanningEngine.comparePriority(snapshot, next, first) > 0 ? next : first).orElseThrow();
            return new Decision(best, requested, "PARTIAL", computation.termination());
        }
        if (!requested.fallbackOnFailure()) {
            return new Decision(null, null, "FAILED", computation.termination());
        }
        var fallbackStrategy = strategies.stream()
                .filter(item -> item.type() == PlanningStrategyType.DETERMINISTIC).findFirst().orElse(null);
        if (fallbackStrategy == null) {
            return new Decision(null, null, "FAILED", "POLICY_UNAVAILABLE");
        }
        var fallback = provider.fallback(snapshot, trace);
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
                context.modelCalls(), Math.max(0, context.modelCalls() - 1), context.verifiedCandidates(),
                context.inputTokens(), context.outputTokens(), 0, 0, context.usageAvailable());
    }
}
