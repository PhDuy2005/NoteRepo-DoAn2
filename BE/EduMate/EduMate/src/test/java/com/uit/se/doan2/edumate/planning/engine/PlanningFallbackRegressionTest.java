package com.uit.se.doan2.edumate.planning.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

class PlanningFallbackRegressionTest {
    @Test
    void anyPreferenceDoesNotSplitFeasibleHour() {
        assertCrossesNoon("ANY");
    }

    @Test
    void morningPreferenceDoesNotSplitFeasibleHour() {
        assertCrossesNoon("MORNING");
    }

    private void assertCrossesNoon(String preference) {
        var day = LocalDate.of(2026, 12, 14);
        var snapshot = new PlanningSnapshot(1, day, day.atTime(11, 30), ZoneId.of("Asia/Ho_Chi_Minh"),
                "test", 60, 60, preference, List.of(new Interval(day.atTime(14, 0), day.plusDays(7).atStartOfDay())),
                List.of(new TaskDemand(1, 1, day.atTime(12, 30), 1, 60, 0),
                        new TaskDemand(2, 1, day.atTime(14, 0), 1, 30, 0)), List.of());
        var generated = PlanningEngine.generate(snapshot);
        assertTrue(generated.valid());
        var result = generated.allocations();
        assertEquals(1, result.size());
        assertEquals(1, result.get(0).taskId());
        assertEquals(day.atTime(11, 30), result.get(0).start());
        assertEquals(day.atTime(12, 30), result.get(0).end());
        assertTrue(PlanningEngine.validate(snapshot, result).valid());
        var candidate = List.of(new Allocation(10, 1, day.atTime(11, 30), day.atTime(12, 0), false, false),
                new Allocation(11, 2, day.atTime(12, 15), day.atTime(12, 45), false, false));
        assertTrue(PlanningEngine.validate(snapshot, candidate).violations().stream()
                .anyMatch(violation -> violation.code().equals("PRIORITY_BELOW_FALLBACK")));
    }

    @Test
    void afternoonPreferencePreservesCapacityAndWinsEqualCapacity() {
        var day = LocalDate.of(2026, 12, 14);
        for (int minutes : List.of(60, 90)) {
            var snapshot = new PlanningSnapshot(1, day, day.atTime(11, 30), ZoneId.of("Asia/Ho_Chi_Minh"),
                    "test", minutes, 90, "AFTERNOON",
                    List.of(new Interval(day.atTime(13, 0), day.plusDays(7).atStartOfDay())),
                    List.of(new TaskDemand(1, 1, day.atTime(13, 0), 1, minutes, 0)), List.of());
            var result = PlanningFallback.baseline(snapshot);
            assertEquals(1, result.size());
            assertEquals(day.atTime(minutes == 60 ? 12 : 11, minutes == 60 ? 0 : 30), result.get(0).start());
            assertEquals(day.atTime(13, 0), result.get(0).end());
        }
    }

    @Test
    void continuesAfterBreakAcrossPreferenceBoundary() {
        var day = LocalDate.of(2026, 12, 14);
        var snapshot = new PlanningSnapshot(1, day, day.atTime(11, 0), ZoneId.of("Asia/Ho_Chi_Minh"),
                "test", 120, 60, "ANY", List.of(new Interval(day.atTime(14, 0), day.plusDays(7).atStartOfDay())),
                List.of(new TaskDemand(1, 1, day.atTime(14, 0), 1, 120, 0),
                        new TaskDemand(2, 1, day.atTime(15, 0), 1, 60, 0)), List.of());
        var generated = PlanningEngine.generate(snapshot);
        assertTrue(generated.valid(), () -> generated.violations().toString());
        var result = generated.allocations();
        assertEquals(2, result.size());
        assertEquals(1, result.get(0).taskId());
        assertEquals(day.atTime(11, 0), result.get(0).start());
        assertEquals(day.atTime(12, 0), result.get(0).end());
        assertEquals(1, result.get(1).taskId());
        assertEquals(day.atTime(12, 15), result.get(1).start());
        assertEquals(day.atTime(13, 15), result.get(1).end());
        var candidate = List.of(new Allocation(10, 1, day.atTime(11, 0), day.atTime(12, 0), false, false),
                new Allocation(11, 2, day.atTime(12, 15), day.atTime(13, 15), false, false));
        assertTrue(PlanningEngine.validate(snapshot, candidate).violations().stream()
                .anyMatch(violation -> violation.code().equals("PRIORITY_BELOW_FALLBACK")));
    }
}
