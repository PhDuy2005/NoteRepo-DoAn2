package com.uit.se.doan2.edumate.planning.domain;

import java.time.Instant;

/** Immutable configuration accepted for a particular planning run. */
public record PlanningRunPolicy(
        PlanningStrategyType strategy, Instant acceptedAt, Instant computeDeadline,
        Instant executionDeadline, int repairCap, String provider, String model,
        String routeIdentity, String promptVersion, String promptHash, String rulesVersion) {
    public PlanningRunPolicy {
        if (strategy == null || acceptedAt == null || computeDeadline == null
                || executionDeadline == null || !computeDeadline.isAfter(acceptedAt)
                || computeDeadline.isAfter(executionDeadline) || repairCap < 0) {
            throw new IllegalArgumentException("Invalid planning policy");
        }
    }
}
