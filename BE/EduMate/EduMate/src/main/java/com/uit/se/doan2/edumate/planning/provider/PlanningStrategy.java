package com.uit.se.doan2.edumate.planning.provider;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

public interface PlanningStrategy {
    PlanningStrategyType type();
    String provenance();
    boolean usesModel();
    String failureReason();
    boolean fallbackOnFailure();
    PlanningEngine.Result execute(PlanningSnapshot snapshot, PlanningExecutionContext context);
}
