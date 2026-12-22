package com.uit.se.doan2.edumate.planning.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Finding;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

class ManualSessionRulesTest {
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    private static final LocalDateTime BASE = WEEK.atTime(8, 0);

    @Test
    void shortRestWarnsButOneMinuteOverlapStillFails() {
        var snapshot = snapshot(180, 0);
        var first = slot(1, 0, 60);
        var shortRest = PlanningEngine.validateManual(snapshot, List.of(first, slot(2, 74, 104)), Set.of());
        assertThat(shortRest.violations()).isEmpty();
        assertThat(shortRest.warnings()).extracting(Finding::code).contains("MANUAL_SHORT_BREAK");
        var sufficientRest = PlanningEngine.validateManual(snapshot, List.of(first, slot(2, 75, 105)), Set.of());
        assertThat(sufficientRest.violations()).isEmpty();
        assertThat(sufficientRest.warnings()).extracting(Finding::code).doesNotContain("MANUAL_SHORT_BREAK");
        var overlap = PlanningEngine.validateManual(snapshot, List.of(first, slot(2, 59, 89)), Set.of(1L, 2L));
        assertThat(overlap.violations()).extracting(Finding::code).contains("BREAK_OR_OVERLAP");
    }

    @Test
    void allowsExactDeadlineAndRejectsLateCapAndOtherWeekReservationDespiteOverride() {
        var atDeadline = PlanningEngine.validateManual(snapshot(180, 0), List.of(slot(1, 0, 180)), Set.of(1L));
        assertThat(atDeadline.violations()).isEmpty();
        var over = PlanningEngine.validateManual(snapshot(179, 1), List.of(slot(1, 1, 181)), Set.of(1L));
        assertThat(over.violations()).extracting(Finding::code)
                .contains("DEADLINE", "DAILY_CAP", "DEMAND_EXCEEDED").doesNotContain("UNAVAILABLE");
    }

    private static PlanningSnapshot snapshot(int cap, int reserved) {
        return new PlanningSnapshot(1, WEEK, BASE, ZoneOffset.UTC, PlanningEngine.RULES_VERSION, cap, 60, "ANY",
                List.of(new Interval(BASE.plusMinutes(150), BASE.plusMinutes(151))),
                List.of(new TaskDemand(1, 1, BASE.plusMinutes(180), 10, 180, reserved)),
                List.of());
    }

    private static Allocation slot(long id, long start, long end) {
        return new Allocation(id, 1, BASE.plusMinutes(start), BASE.plusMinutes(end), false, false);
    }
}
