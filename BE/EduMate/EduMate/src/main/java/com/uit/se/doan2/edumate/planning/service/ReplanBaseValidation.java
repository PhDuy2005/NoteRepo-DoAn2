package com.uit.se.doan2.edumate.planning.service;

import java.util.List;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

final class ReplanBaseValidation {
    private final ReplanIdentity replanIdentity;

    ReplanBaseValidation(ReplanIdentity replanIdentity) {
        this.replanIdentity = replanIdentity;
    }

    void validate(long owner, List<PlanSession> captured, List<PlanSession> base) {
        if (captured.size() != base.size()) {
            throw new IllegalStateException("Replan base changed");
        }
        for (int i = 0; i < base.size(); i++) {
            var old = captured.get(i);
            var current = base.get(i);
            if (!sameBase(old, current)) {
                throw new IllegalStateException("Replan base changed");
            }
            replanIdentity.validateOrigin(owner, current);
        }
    }

    private static boolean sameBase(PlanSession old, PlanSession current) {
        return java.util.Objects.equals(old.getId(), current.getId()) && old.sameExecution(current)
                && old.isPinned() == current.isPinned() && sameFacts(old, current);
    }

    private static boolean sameFacts(PlanSession old, PlanSession current) {
        return java.util.Objects.equals(old.getSource(), current.getSource())
                && java.util.Objects.equals(old.getReasonFacts(), current.getReasonFacts())
                && java.util.Objects.equals(old.getExplanationOriginRevisionId(),
                        current.getExplanationOriginRevisionId())
                && java.util.Objects.equals(old.getOverrideOriginAllocationId(),
                        current.getOverrideOriginAllocationId());
    }

}
