package com.uit.se.doan2.edumate.planning.domain;

/** Safe terminal disposition and usage persisted with the run receipt. */
public record PlanningRunTerminal(
        String outcome, String termination, PlanningStrategyType actualStrategy, String provenance,
        Long queueMillis, Long computeMillis, Long elapsedMillis, Integer modelCalls,
        Integer repairs, Integer verifiedCandidates, Long inputTokens, Long outputTokens,
        Integer toolCalls, Integer delegations, boolean usageAvailable) {
    public PlanningRunTerminal withElapsed(long elapsed) {
        return new PlanningRunTerminal(outcome, termination, actualStrategy, provenance, queueMillis,
                computeMillis, elapsed, modelCalls, repairs, verifiedCandidates, inputTokens, outputTokens,
                toolCalls, delegations, usageAvailable);
    }
}
