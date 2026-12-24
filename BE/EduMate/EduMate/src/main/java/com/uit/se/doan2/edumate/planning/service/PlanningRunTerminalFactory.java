package com.uit.se.doan2.edumate.planning.service;

import java.time.Duration;
import java.time.Instant;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions.Claim;

final class PlanningRunTerminalFactory {
    private PlanningRunTerminalFactory() { }

    static PlanningRunTerminal failureTerminal(
            Claim claim, String status, String error,
            PlanningRunTerminal previous, Instant now) {
        Long elapsed = claim.policy() == null ? null : Duration.between(claim.policy().acceptedAt(), now).toMillis();
        if (previous == null) {
            return new PlanningRunTerminal(
                    status, error, null, null, null, null, elapsed, null, null, null,
                    null, null, null, null, false);
        }
        var terminal = new PlanningRunTerminal(
                status, error, previous.actualStrategy(), null, previous.queueMillis(), previous.computeMillis(),
                elapsed, previous.modelCalls(), previous.repairs(), previous.verifiedCandidates(),
                previous.inputTokens(), previous.outputTokens(), previous.toolCalls(), previous.delegations(),
                previous.usageAvailable(), previous.generationAttempts());
        return previous.progress() == null ? terminal
                : terminal.withProgress(previous.progress().terminal(false, false));
    }

}
