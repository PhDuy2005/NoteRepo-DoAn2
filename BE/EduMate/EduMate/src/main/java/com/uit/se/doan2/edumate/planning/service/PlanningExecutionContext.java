package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.service.PlanningBudgetPlanner.Grant;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;

/** Per-claim budget and verified candidate pool. All boundary decisions share one lock. */
public final class PlanningExecutionContext {
    private final Instant deadline;
    private final TraceContext trace;
    private final PlanningBudgetPlanner budget;
    private final AgentPolicy agentPolicy;
    private final boolean multiAgent;
    private final PlanningRunPolicy.MultiAgentPolicy multiPolicy;
    @lombok.Getter
    private final PlanningProgressTracker progress;
    private final List<PlanningEngine.Result> candidates = new ArrayList<>();
    private final Map<PlanningEngine.Result, Integer> candidateOrder = new IdentityHashMap<>();
    private final PlanningTransportCalls activeCalls = new PlanningTransportCalls();
    private boolean started;
    private PlanningEngine.Result submittedCandidate;
    private String stopReason;
    private final PlanningTokenUsage tokenUsage = new PlanningTokenUsage();

    public PlanningExecutionContext(Instant deadline, TraceContext trace, Clock clock) {
        this(deadline, trace, clock, 3);
    }

    public PlanningExecutionContext(Instant deadline, TraceContext trace, Clock clock, int repairCap) {
        this.deadline = deadline;
        this.trace = trace;
        this.budget = new PlanningBudgetPlanner(deadline, clock, repairCap);
        this.agentPolicy = null;
        this.multiAgent = false;
        this.multiPolicy = null;
        this.progress = PlanningProgressTracker.INACTIVE;
    }

    public PlanningExecutionContext(PlanningRunPolicy policy, TraceContext trace, Clock clock) {
        this(policy, trace, clock, PlanningProgressTracker.INACTIVE);
    }

    PlanningExecutionContext(PlanningRunPolicy policy, TraceContext trace, Clock clock,
            PlanningProgressTracker progress) {
        this.deadline = policy.computeDeadline();
        this.trace = trace;
        this.budget = new PlanningBudgetPlanner(policy, clock);
        this.agentPolicy = policy.agentPolicy();
        this.multiAgent = policy.strategy()
                == com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType.MULTI_AGENT;
        this.multiPolicy = policy.multiAgentPolicy();
        this.progress = progress;
    }

    public Instant computeDeadline() {
        return deadline;
    }

    public TraceContext traceContext() {
        return trace;
    }

    public AgentPolicy agentPolicy() {
        return agentPolicy;
    }

    public PlanningRunPolicy.MultiAgentPolicy multiAgentPolicy() {
        return multiPolicy;
    }

    private boolean multiClosed() {
        return submittedCandidate != null || stopReason != null;
    }

    public synchronized int tryStartMultiStep() {
        if (multiClosed()) {
            return 0;
        }
        var grant = budget.tryStartMultiModel(PlanningBudgetPlanner.BranchRole.OTHER, false);
        return grant.allowed() ? budget.modelCalls() : 0;
    }

    public synchronized Grant tryStartMultiTool(int step) {
        return multiClosed() ? budget.denied("RUN_CLOSED")
                : budget.tryStartMultiTool(step);
    }

    public synchronized AutoCloseable tryStartMultiDelegation(boolean planner) {
        if (multiClosed()) {
            return null;
        }
        return planner ? budget.tryStartPlannerDelegation() : budget.tryStartDelegation();
    }

    public synchronized java.util.List<AutoCloseable> tryStartMultiDelegationBatch(java.util.List<Boolean> planners) {
        if (multiClosed()) {
            return java.util.List.of();
        }
        return budget.tryStartDelegationBatch(planners).grants();
    }

    public synchronized void rollbackMultiDelegationBatch(java.util.List<Boolean> planners) {
        budget.rollbackDelegationBatch(planners);
    }

    public record DelegationBatch(java.util.List<AutoCloseable> grants, String denial) { }

    public synchronized String multiRoleLimitReason(java.util.List<Boolean> planners) {
        synchronized (budget) {
            return PlanningDelegationDenial.roleLimit(planners, budget.denied(null).remainingProposals(),
                    budget.delegations(), multiPolicy.maxDelegations());
        }
    }

    public synchronized DelegationBatch reserveMultiDelegationBatch(java.util.List<Boolean> planners) {
        if (multiClosed()) {
            return new DelegationBatch(java.util.List.of(), "RUN_CLOSED");
        }
        return budget.tryStartDelegationBatch(planners);
    }

    public synchronized Duration remainingComputeTime() {
        return budget.remainingComputeTime();
    }

    public synchronized boolean registerTransport(String invocation, okhttp3.Call call) {
        if (!computeOpen() || stopReason != null || submittedCandidate != null) {
            call.cancel();
            return false;
        }
        activeCalls.register(invocation, call);
        return true;
    }

    public synchronized void unregisterTransport(String invocation, okhttp3.Call call) {
        activeCalls.unregister(invocation, call);
    }

    public synchronized void cancelTransport(String invocation) {
        activeCalls.cancel(invocation);
    }

    public synchronized boolean computeOpen() {
        return budget.computeOpen();
    }

    synchronized boolean tryStartStrategy() {
        if (started) {
            return false;
        }
        started = computeOpen();
        return started;
    }

    synchronized boolean started() {
        return started;
    }

    public synchronized boolean tryStartDeterministic() {
        return budget.tryStartDeterministic();
    }

    synchronized boolean tryStartFallback() {
        return budget.tryStartFallback();
    }

    public synchronized boolean tryStartModelAttempt(int attempt) {
        return budget.tryStartWorkflowAttempt(attempt);
    }

    public synchronized int tryStartAgentStep() {
        return submittedCandidate != null ? 0 : budget.tryStartAgentStep();
    }

    public synchronized Grant tryStartAgentTool(int step, boolean proposal) {
        return submittedCandidate != null ? budget.denied("ALREADY_SUBMITTED")
                : budget.tryStartAgentTool(step, proposal);
    }

    @SuppressWarnings("PMD.CompareObjectsWithEquals") // Only the claim's registered verifier result may be selected.
    public synchronized boolean trySubmitCandidate(PlanningEngine.Result candidate) {
        if ((agentPolicy == null && !multiAgent) || submittedCandidate != null || (multiAgent && stopReason != null)
                || !computeOpen()
                || candidates.stream().noneMatch(registered -> registered == candidate)) {
            return false;
        }
        submittedCandidate = candidate;
        return true;
    }

    /** The verified selection is final even if the provider thread finishes housekeeping after the cutoff. */
    synchronized PlanningEngine.Result submittedCandidate() {
        return submittedCandidate;
    }

    public synchronized boolean registerCandidate(PlanningEngine.Result candidate) {
        return registerCandidate(candidate, candidates.size());
    }

    public synchronized boolean registerCandidate(PlanningEngine.Result candidate, int grantOrder) {
        int capacity = agentPolicy == null ? 4 : agentPolicy.maxCandidates();
        if (submittedCandidate != null || (multiAgent && stopReason != null) || !computeOpen()
                || candidate == null || !candidate.valid()
                || candidates.size() >= capacity) {
            return false;
        }
        candidates.add(candidate);
        candidateOrder.put(candidate, grantOrder);
        return true;
    }

    public synchronized void recordStopReason(String reason) {
        if (submittedCandidate == null && stopReason == null && computeOpen()) {
            stopReason = reason;
        }
    }

    synchronized String stopReason() {
        return stopReason;
    }

    public synchronized void recordTokens(Integer in, Integer out) {
        if (submittedCandidate != null || !computeOpen()) {
            return;
        }
        tokenUsage.record(in, out);
    }

    synchronized void close() {
        budget.close();
        activeCalls.cancelAll();
    }

    synchronized List<PlanningEngine.Result> candidates() {
        return candidates.stream().sorted(java.util.Comparator.comparingInt(candidateOrder::get)).toList();
    }

    synchronized int verifiedCandidates() {
        return candidates.size();
    }

    synchronized int modelCalls() {
        return budget.modelCalls();
    }

    synchronized int toolCalls() {
        return budget.toolCalls();
    }

    synchronized int generationAttempts() {
        return budget.generationAttempts();
    }

    synchronized int repairs() {
        return Math.max(0, generationAttempts() - 1);
    }

    synchronized int delegations() {
        return budget.delegations();
    }

    synchronized Long inputTokens() {
        return tokenUsage.input();
    }

    synchronized Long outputTokens() {
        return tokenUsage.output();
    }

    synchronized boolean usageAvailable() {
        return tokenUsage.complete(modelCalls());
    }
}
