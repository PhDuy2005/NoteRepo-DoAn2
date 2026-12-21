package com.uit.se.doan2.edumate.planning.provider;

import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

@Component
public class DeterministicPlanningStrategy implements PlanningStrategy {
    public PlanningStrategyType type() {
        return PlanningStrategyType.DETERMINISTIC;
    }
    public String provenance() {
        return "RULE_BASED";
    }
    public boolean usesModel() {
        return false;
    }
    public String failureReason() {
        return "PLAN_INVALID";
    }
    public boolean fallbackOnFailure() {
        return false;
    }
    public PlanningEngine.Result execute(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        if (!context.tryStartDeterministic()) {
            throw new IllegalStateException("DETERMINISTIC_BUDGET_UNAVAILABLE");
        }
        PlanningEngine.Result result = PlanningEngine.generate(snapshot);
        if (!result.valid()) {
            throw new IllegalStateException("DETERMINISTIC_INVALID");
        }
        context.registerCandidate(result);
        return result;
    }
}
