package com.uit.se.doan2.edumate.planning.domain;

/** Safe terminal disposition and usage persisted with the run receipt. */
public record PlanningRunTerminal(
        String outcome, String termination, PlanningStrategyType actualStrategy, String provenance,
        Long queueMillis, Long computeMillis, Long elapsedMillis, Integer modelCalls,
        Integer repairs, Integer verifiedCandidates, Long inputTokens, Long outputTokens,
        Integer toolCalls, Integer delegations, boolean usageAvailable, Integer generationAttempts,
        PlanningRunProgress progress) {
    public PlanningRunTerminal(
            String outcome, String termination, PlanningStrategyType actualStrategy, String provenance,
            Long queueMillis, Long computeMillis, Long elapsedMillis, Integer modelCalls,
            Integer repairs, Integer verifiedCandidates, Long inputTokens, Long outputTokens,
            Integer toolCalls, Integer delegations, boolean usageAvailable, Integer generationAttempts) {
        this(outcome, termination, actualStrategy, provenance, queueMillis, computeMillis, elapsedMillis,
                modelCalls, repairs, verifiedCandidates, inputTokens, outputTokens, toolCalls, delegations,
                usageAvailable, generationAttempts, null);
    }

    public PlanningRunTerminal(
            String outcome, String termination, PlanningStrategyType actualStrategy, String provenance,
            Long queueMillis, Long computeMillis, Long elapsedMillis, Integer modelCalls,
            Integer repairs, Integer verifiedCandidates, Long inputTokens, Long outputTokens,
            Integer toolCalls, Integer delegations, boolean usageAvailable) {
        this(outcome, termination, actualStrategy, provenance, queueMillis, computeMillis, elapsedMillis,
                modelCalls, repairs, verifiedCandidates, inputTokens, outputTokens, toolCalls, delegations,
                usageAvailable, null);
    }

    public PlanningRunTerminal withElapsed(long elapsed) {
        return new PlanningRunTerminal(outcome, termination, actualStrategy, provenance, queueMillis,
                computeMillis, elapsed, modelCalls, repairs, verifiedCandidates, inputTokens, outputTokens,
                toolCalls, delegations, usageAvailable, generationAttempts, progress);
    }

    public PlanningRunTerminal withProgress(PlanningRunProgress snapshot) {
        return new PlanningRunTerminal(outcome, termination, actualStrategy, provenance, queueMillis, computeMillis,
                elapsedMillis, modelCalls, repairs, verifiedCandidates, inputTokens, outputTokens, toolCalls,
                delegations, usageAvailable, generationAttempts, snapshot);
    }
}
