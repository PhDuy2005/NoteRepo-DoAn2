package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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
    private final List<PlanningEngine.Result> candidates = new ArrayList<>();
    private boolean started;
    private PlanningEngine.Result submittedCandidate;
    private String stopReason;
    private int tokenReports;
    private Long inputTokens;
    private Long outputTokens;

    public PlanningExecutionContext(Instant deadline, TraceContext trace, Clock clock) {
        this(deadline, trace, clock, 3);
    }

    public PlanningExecutionContext(Instant deadline, TraceContext trace, Clock clock, int repairCap) {
        this.deadline = deadline;
        this.trace = trace;
        this.budget = new PlanningBudgetPlanner(deadline, clock, repairCap);
        this.agentPolicy = null;
    }

    public PlanningExecutionContext(PlanningRunPolicy policy, TraceContext trace, Clock clock) {
        this.deadline = policy.computeDeadline();
        this.trace = trace;
        this.budget = new PlanningBudgetPlanner(policy, clock);
        this.agentPolicy = policy.agentPolicy();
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

    public synchronized Duration remainingComputeTime() {
        return budget.remainingComputeTime();
    }

    public synchronized boolean computeOpen() {
        return budget.computeOpen();
    }

    synchronized boolean tryStartStrategy() {
        if (started || !computeOpen()) {
            return false;
        }
        started = true;
        return true;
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
        if (agentPolicy == null || submittedCandidate != null || !computeOpen()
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
        int capacity = agentPolicy == null ? 4 : agentPolicy.maxCandidates();
        if (submittedCandidate != null || !computeOpen() || candidate == null || !candidate.valid()
                || candidates.size() >= capacity) {
            return false;
        }
        candidates.add(candidate);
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
        boolean hasInput = in != null && in >= 0;
        boolean hasOutput = out != null && out >= 0;
        if (hasInput) {
            inputTokens = (inputTokens == null ? 0L : inputTokens) + in;
        }
        if (hasOutput) {
            outputTokens = (outputTokens == null ? 0L : outputTokens) + out;
        }
        if (hasInput && hasOutput) {
            tokenReports++;
        }
    }

    synchronized void close() {
        budget.close();
    }

    synchronized List<PlanningEngine.Result> candidates() {
        return List.copyOf(candidates);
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
        return inputTokens;
    }

    synchronized Long outputTokens() {
        return outputTokens;
    }

    synchronized boolean usageAvailable() {
        return modelCalls() == tokenReports;
    }
}
