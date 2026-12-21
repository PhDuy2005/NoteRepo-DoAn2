package com.uit.se.doan2.edumate.planning.domain;

import java.time.Instant;

/** Immutable configuration accepted for a particular planning run. */
public record PlanningRunPolicy(
        PlanningStrategyType strategy, Instant acceptedAt, Instant computeDeadline,
        Instant executionDeadline, int repairCap, String provider, String model,
        String routeIdentity, String promptVersion, String promptHash, String rulesVersion,
        AgentPolicy agentPolicy, MultiAgentPolicy multiAgentPolicy) {

    public record MultiAgentPolicy(String version, int maxModelCalls, int maxToolCalls,
            int maxDelegations, int maxSupervisorTurns, int maxPlannerTurns, int maxCriticTurns,
            int maxPlannerDelegations, int maxCriticDelegations, int appSlots) {
    }

    public record AgentPolicy(String version, int maxSteps, int maxOutputTokens,
            int maxToolBytes, int maxHistoryBytes, int maxResponseBytes, int maxAllocations,
            int maxCandidates, int repeatThreshold, int cycleRepetitions) {

        public static AgentPolicy current() {
            return new AgentPolicy("w6.3-v1", 12, 4096, 64 * 1024, 256 * 1024,
                    256 * 1024, 336, 4, 3, 2);
        }
    }

    public PlanningRunPolicy {
        if (strategy == null || acceptedAt == null || computeDeadline == null
                || executionDeadline == null || !computeDeadline.isAfter(acceptedAt)
                || computeDeadline.isAfter(executionDeadline) || repairCap < 0) {
            throw new IllegalArgumentException("Invalid planning policy");
        }
    }

    public PlanningRunPolicy(PlanningStrategyType strategy, Instant acceptedAt,
            Instant computeDeadline, Instant executionDeadline, int repairCap, String provider,
            String model, String routeIdentity, String promptVersion, String promptHash,
            String rulesVersion, AgentPolicy agentPolicy) {
        this(strategy, acceptedAt, computeDeadline, executionDeadline, repairCap, provider, model,
                routeIdentity, promptVersion, promptHash, rulesVersion, agentPolicy, null);
    }

    public PlanningRunPolicy(PlanningStrategyType strategy, Instant acceptedAt,
            Instant computeDeadline, Instant executionDeadline, int repairCap, String provider,
            String model, String routeIdentity, String promptVersion, String promptHash,
            String rulesVersion) {
        this(strategy, acceptedAt, computeDeadline, executionDeadline, repairCap, provider, model,
                routeIdentity, promptVersion, promptHash, rulesVersion, null, null);
    }
}
