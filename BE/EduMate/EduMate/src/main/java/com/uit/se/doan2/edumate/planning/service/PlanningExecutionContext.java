package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;

/** Per-claim budget and verified candidate pool. All boundary decisions share one lock. */
public final class PlanningExecutionContext {
    private final Instant deadline;
    private final TraceContext trace;
    private final Clock clock;
    private final int maxAttempts;
    private final List<PlanningEngine.Result> candidates = new ArrayList<>();
    private boolean started;
    private boolean closed;
    private int calls;
    private int tokenReports;
    private Long inputTokens;
    private Long outputTokens;

    public PlanningExecutionContext(Instant deadline, TraceContext trace, Clock clock) {
        this(deadline, trace, clock, 3);
    }
    public PlanningExecutionContext(Instant deadline, TraceContext trace, Clock clock, int repairCap) {
        this.deadline = deadline;
        this.trace = trace;
        this.clock = clock;
        this.maxAttempts = 1 + Math.clamp(repairCap, 0, 3);
    }
    public Instant computeDeadline() {
        return deadline;
    }
    public TraceContext traceContext() {
        return trace;
    }
    public synchronized boolean computeOpen() {
        return !closed && clock.instant().isBefore(deadline);
    }
    synchronized boolean tryStartStrategy() {
        started = computeOpen();
        return started;
    }
    synchronized boolean started() {
        return started;
    }
    public synchronized boolean tryStartModelAttempt(int attempt) {
        if (!computeOpen() || attempt > maxAttempts || attempt != calls + 1) {
            return false;
        }
        calls++;
        return true;
    }
    public synchronized boolean registerCandidate(PlanningEngine.Result candidate) {
        if (!computeOpen() || candidate == null || !candidate.valid() || candidates.size() >= 4) {
            return false;
        }
        candidates.add(candidate);
        return true;
    }
    public synchronized void recordTokens(Integer in, Integer out) {
        if (closed) {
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
        closed = true;
    }
    synchronized List<PlanningEngine.Result> candidates() {
        return List.copyOf(candidates);
    }
    synchronized int verifiedCandidates() {
        return candidates.size();
    }
    synchronized int modelCalls() {
        return calls;
    }
    synchronized Long inputTokens() {
        return inputTokens;
    }
    synchronized Long outputTokens() {
        return outputTokens;
    }
    synchronized boolean usageAvailable() {
        return calls == tokenReports;
    }
}
