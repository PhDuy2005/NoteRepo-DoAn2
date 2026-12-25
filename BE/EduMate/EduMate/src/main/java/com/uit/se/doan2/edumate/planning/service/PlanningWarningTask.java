package com.uit.se.doan2.edumate.planning.service;

final class PlanningWarningTask {
    private PlanningWarningTask() {}

    static Long warningTaskId(String code, String evidence) {
        return switch (code) {
            case "RESIDUAL_BELOW_MINIMUM", "UNSCHEDULED_DEMAND" -> Long.valueOf(evidence);
            default -> null;
        };
    }

}
