package com.uit.se.doan2.edumate.planning.service;

import java.util.List;

/** Classifies a rejected batch while the budget lock is held. */
final class PlanningDelegationDenial {
    private PlanningDelegationDenial() { }

    static String roleLimit(List<Boolean> planners, int remainingProposals, int delegations, int maxDelegations) {
        if (planners.stream().filter(Boolean::booleanValue).count() > remainingProposals) {
            return "PROPOSAL_LIMIT";
        }
        return delegations + planners.size() > maxDelegations ? "DELEGATION_LIMIT" : "ROLE_LIMIT";
    }

    static PlanningExecutionContext.DelegationBatch batch(List<AutoCloseable> grants, boolean open,
            List<Boolean> planners, int proposals, int maxProposals, int delegations, int maxDelegations) {
        String denial = grants.isEmpty() ? reason(open, planners, proposals, maxProposals,
                delegations, maxDelegations) : null;
        return new PlanningExecutionContext.DelegationBatch(grants, denial);
    }

    private static String reason(boolean open, List<Boolean> planners, int proposals, int maxProposals,
            int delegations, int maxDelegations) {
        if (!open) {
            return "COMPUTE_DEADLINE";
        }
        if (proposals + planners.stream().filter(Boolean::booleanValue).count() > maxProposals) {
            return "PROPOSAL_LIMIT";
        }
        if (delegations + planners.size() > maxDelegations) {
            return "DELEGATION_LIMIT";
        }
        return "BUSY";
    }
}
