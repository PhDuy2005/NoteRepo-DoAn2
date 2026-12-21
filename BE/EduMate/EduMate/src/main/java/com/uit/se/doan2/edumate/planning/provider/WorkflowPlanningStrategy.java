package com.uit.se.doan2.edumate.planning.provider;

import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

@Component
public class WorkflowPlanningStrategy implements PlanningStrategy {
    private final PlanningProvider provider;
    public WorkflowPlanningStrategy(PlanningProvider provider) {
        this.provider = provider;
    }
    public PlanningStrategyType type() {
        return PlanningStrategyType.WORKFLOW;
    }
    public String provenance() {
        return "AI";
    }
    public boolean usesModel() {
        return true;
    }
    public String failureReason() {
        return "PROVIDER_FAILED";
    }
    public boolean fallbackOnFailure() {
        return true;
    }
    public PlanningEngine.Result execute(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        return provider.generateWorkflow(snapshot, context.computeDeadline(), context.traceContext(), context);
    }
}
