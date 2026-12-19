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
    public PlanningEngine.Result execute(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        PlanningEngine.Result result = PlanningEngine.generate(snapshot);
        if (!result.valid()) {
            throw new IllegalStateException("DETERMINISTIC_INVALID");
        }
        return result;
    }
}
