package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Activity;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Phase;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunProgress.Role;

class PlanningProgressTrackerTest {
    @Test
    void groupsActiveRolesAndKeepsRepairUntilItsOwnJobFinishes() {
        var states = new ArrayList<PlanningRunProgress>();
        var tracker = new PlanningProgressTracker(states::add);
        tracker.phase(Phase.PREPARE, false);
        tracker.phase(Phase.BUILD, false);

        tracker.jobCancelled("cancelled");
        tracker.jobStarted("cancelled", Role.CRITIC, false);
        assertThat(states).hasSize(2);
        tracker.jobStarted("planner", Role.PLANNER, false);
        tracker.jobStarted("repair", Role.PLANNER, true);
        tracker.jobStarted("critic", Role.CRITIC, false);
        assertThat(states.getLast().activeRoles()).containsExactly(Role.PLANNER, Role.CRITIC);
        assertThat(states.getLast().activity()).isEqualTo(Activity.REFINE);
        tracker.jobFinished("planner");
        assertThat(states).hasSize(5);
        tracker.jobFinished("critic");
        assertThat(states.getLast().activeRoles()).containsExactly(Role.PLANNER);
        assertThat(states.getLast().activity()).isEqualTo(Activity.REFINE);
        tracker.jobFinished("repair");
        assertThat(states.getLast().activeRoles()).isEmpty();
        assertThat(states.getLast().activity()).isNull();
        var frozen = tracker.seal();
        tracker.jobStarted("late", Role.CRITIC, false);
        assertThat(states).hasSize(7);
        assertThat(frozen).isEqualTo(states.getLast());
    }

    @Test
    void fallbackDoesNotMarkUnstartedBuildOrUncheckedResultsDone() {
        var states = new ArrayList<PlanningRunProgress>();
        var tracker = new PlanningProgressTracker(states::add);
        tracker.phase(Phase.PREPARE, false);
        tracker.checking(false);
        assertThat(states.getLast().completed()).containsExactly(Phase.PREPARE);

        tracker.phase(Phase.BUILD, true);
        tracker.jobStarted("late", Role.PLANNER, true);
        assertThat(states.getLast().completed()).containsExactly(Phase.PREPARE);
        assertThat(states.getLast().activeRoles()).isEmpty();
        assertThat(states.getLast().fallback()).isTrue();
    }
}
