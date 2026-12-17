package com.uit.se.doan2.edumate.planning.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

class PlanningSummaryTest {
    @Test
    void unionBusyAndCutoffAndReservationsAreNotDoubleCounted() {
        var week = LocalDate.of(2026, 12, 14);
        var snapshot =
                new PlanningSnapshot(
                        1,
                        week,
                        week.atTime(23, 0),
                        ZoneOffset.UTC,
                        "v1",
                        120,
                        60,
                        "ANY",
                        List.of(
                                new PlanningSnapshot.Interval(
                                        week.atTime(23, 0), week.atTime(23, 30)),
                                new PlanningSnapshot.Interval(
                                        week.atTime(23, 15), week.atTime(23, 45))),
                        List.of(
                                new PlanningSnapshot.TaskDemand(
                                        3, 1, week.plusDays(7).atStartOfDay(), 1, 180, 60)),
                        List.of());
        var result = PlanningEngine.generate(snapshot);
        var summary =
                PlanningSummary.build(
                        snapshot,
                        result,
                        new com.uit.se.doan2.edumate.planning.provider.PlanningProvider.Result(
                                result.allocations(), "RULE_BASED"));
        assertEquals(735, summary.get("capacityMinutes"));
        assertEquals(120, summary.get("demandMinutes"));
        assertEquals(120, summary.get("allocatedMinutes"));
        assertEquals(0, summary.get("shortfallMinutes"));
        assertEquals("UPPER_BOUND", summary.get("capacityKind"));
    }
}
