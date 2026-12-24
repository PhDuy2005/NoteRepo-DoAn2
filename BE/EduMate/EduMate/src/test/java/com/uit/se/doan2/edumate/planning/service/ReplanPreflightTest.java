package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

class ReplanPreflightTest {
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);

    private PlanningSnapshot snapshot(List<TaskDemand> tasks, List<Interval> busy, List<Allocation> pins) {
        return new PlanningSnapshot(1, WEEK, WEEK.atTime(8, 0), ZoneOffset.UTC, "W5-1", 240, 60, "ANY",
                busy, tasks, pins, Map.of());
    }

    @Test
    void distinguishesNoDemandCapacityAndTimeBudget() {
        var task = new TaskDemand(1, 1, WEEK.atTime(12, 0), 5, 60, 0);
        assertThat(ReplanPreflight.evaluate(snapshot(List.of(), List.of(), List.of()), () -> true))
                .isEqualTo(ReplanPreflight.Result.NO_DEMAND);
        assertThat(ReplanPreflight.evaluate(snapshot(List.of(task), List.of(), List.of()), () -> true))
                .isEqualTo(ReplanPreflight.Result.DEMAND);
        var busy = new Interval(WEEK.atTime(8, 0), WEEK.atTime(12, 0));
        assertThat(ReplanPreflight.evaluate(snapshot(List.of(task), List.of(busy), List.of()), () -> true))
                .isEqualTo(ReplanPreflight.Result.NO_CAPACITY);
        assertThat(ReplanPreflight.warnings(snapshot(List.of(task), List.of(busy), List.of()),
                ReplanPreflight.Result.NO_CAPACITY)).anySatisfy(warning -> {
                    assertThat(warning.code()).isEqualTo("NO_AVAILABLE_SLOTS");
                    assertThat(warning.unscheduledMinutes()).isEqualTo(60);
                });
        var residual = new TaskDemand(2, 1, WEEK.atTime(12, 0), 5, 20, 0);
        assertThat(ReplanPreflight.warnings(snapshot(List.of(residual), List.of(), List.of()),
                ReplanPreflight.Result.NO_DEMAND)).anySatisfy(warning -> {
                    assertThat(warning.code()).isEqualTo("RESIDUAL_BELOW_MINIMUM");
                    assertThat(warning.unscheduledMinutes()).isEqualTo(20);
                });
        assertThat(ReplanPreflight.evaluate(snapshot(List.of(task), List.of(busy), List.of()), () -> false))
                .isEqualTo(ReplanPreflight.Result.UNKNOWN);
    }

    @Test
    void pinnedBusyConflictContainsOwnerSafeDetails() {
        var task = new TaskDemand(1, 1, WEEK.atTime(12, 0), 5, 60, 0);
        var pin = new Allocation(10, 1, WEEK.atTime(9, 0), WEEK.atTime(10, 0), true, false);
        var busy = new Interval(WEEK.atTime(9, 0), WEEK.atTime(10, 0));
        var warnings = ReplanPreflight.pinnedConflicts(snapshot(List.of(task), List.of(busy), List.of(pin)));
        assertThat(warnings).singleElement().satisfies(warning -> {
            assertThat(warning.code()).isEqualTo("UNAVAILABLE");
            assertThat(warning.logicalSessionId()).isEqualTo(10L);
            assertThat(warning.taskId()).isEqualTo(1L);
            assertThat(warning.startAt()).isEqualTo(pin.start().toInstant(ZoneOffset.UTC));
        });
    }

    @Test
    void aggregateDailyAndOverlapFindingsIdentifyPins() {
        var task = new TaskDemand(1, 1, WEEK.atTime(16, 0), 5, 180, 0);
        var first = new Allocation(10, 1, WEEK.atTime(9, 0), WEEK.atTime(10, 0), true, false);
        var second = new Allocation(11, 1, WEEK.atTime(9, 30), WEEK.atTime(10, 30), true, false);
        var snapshot = new PlanningSnapshot(1, WEEK, WEEK.atTime(8, 0), ZoneOffset.UTC, "W5-1", 60, 60, "ANY",
                List.of(), List.of(task), List.of(first, second), Map.of());
        var warnings = ReplanPreflight.pinnedConflicts(snapshot);
        assertThat(warnings).anyMatch(w -> w.code().equals("DAILY_CAP") && w.logicalSessionId() == 10);
        assertThat(warnings).anyMatch(w -> w.code().equals("BREAK_OR_OVERLAP") && w.logicalSessionId() == 10);
    }
}
