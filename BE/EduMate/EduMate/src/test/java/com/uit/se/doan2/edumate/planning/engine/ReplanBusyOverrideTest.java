package com.uit.se.doan2.edumate.planning.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ReplanBusyOverrideTest {
    @Test
    void onlyExactAuditedSlotReceivesBusyWaiver() {
        var week = LocalDate.of(2026, 12, 14);
        var start = week.atTime(10, 0);
        var end = start.plusHours(1);
        var original = new PlanningSnapshot.Allocation(20, 5, start, end, false, false);
        var snapshot = new PlanningSnapshot(1, week, week.atTime(8, 0), ZoneOffset.UTC, "W5-1", 240, 60, "ANY",
                List.of(new PlanningSnapshot.Interval(start, end)),
                List.of(new PlanningSnapshot.TaskDemand(5, 1, week.plusDays(1).atStartOfDay(), 5, 60, 0)),
                List.of(), Map.of(), List.of(original));
        var exact = new PlanningSnapshot.Allocation(999, 5, start, end, false, false);
        var changed = new PlanningSnapshot.Allocation(999, 5, start.plusMinutes(15), end.plusMinutes(15), false, false);
        assertThat(PlanningEngine.validate(snapshot, List.of(exact)).violations())
                .noneMatch(v -> v.code().equals("UNAVAILABLE"));
        assertThat(PlanningEngine.validate(snapshot, List.of(changed)).violations())
                .anyMatch(v -> v.code().equals("UNAVAILABLE"));
        assertThat(PlanningEngine.validatePersisted(snapshot, List.of(original)).valid()).isTrue();
        assertThat(PlanningEngine.validatePersisted(snapshot, List.of(exact)).violations())
                .extracting(PlanningEngine.Finding::code).contains("UNAVAILABLE");
    }
}
