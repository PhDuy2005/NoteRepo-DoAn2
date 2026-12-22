package com.uit.se.doan2.edumate.planning.domain;

import java.util.List;

public record PlanningRunProgress(long seq, Phase phase, List<Phase> completed,
        List<Role> activeRoles, Activity activity, boolean fallback) {
    public enum Phase { PREPARE, BUILD, CHECK, SAVE }

    public enum Role { SUPERVISOR, PLANNER, CRITIC }

    public enum Activity { REFINE, SINGLE_AGENT }

    public PlanningRunProgress {
        completed = List.copyOf(completed);
        activeRoles = List.copyOf(activeRoles);
    }

    public PlanningRunProgress terminal(boolean succeeded, boolean usedFallback) {
        if (succeeded) {
            return new PlanningRunProgress(seq + 1, Phase.SAVE, List.of(Phase.values()),
                    List.of(), null, usedFallback);
        }
        return new PlanningRunProgress(seq + 1, phase, completed, List.of(), null, fallback);
    }
}
