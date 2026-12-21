package com.uit.se.doan2.edumate.planning.service;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;

/** Pure policy limits used when creating a per-run budget. */
final class PlanningBudgetLimits {
    private PlanningBudgetLimits() { }

    static int modelCalls(PlanningStrategyType strategy, int proposals, int agentSteps, int multiModelLimit) {
        return switch (strategy) {
            case DETERMINISTIC -> 0;
            case WORKFLOW -> proposals;
            case SINGLE_AGENT -> agentSteps;
            case MULTI_AGENT -> Math.max(0, multiModelLimit);
        };
    }

    static int toolCalls(PlanningStrategyType strategy, int agentSteps, int multiModelLimit) {
        return strategy == PlanningStrategyType.SINGLE_AGENT ? agentSteps
                : strategy == PlanningStrategyType.MULTI_AGENT ? Math.max(0, multiModelLimit) : 0;
    }
}
