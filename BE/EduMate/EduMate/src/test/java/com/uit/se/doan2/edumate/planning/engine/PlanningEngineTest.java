package com.uit.se.doan2.edumate.planning.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

class PlanningEngineTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDateTime CUTOFF = MONDAY.atTime(8, 0);
    private static final LocalDateTime DEADLINE = MONDAY.atTime(18, 0);

    private TaskDemand task(long id, int minutes) {
        return new TaskDemand(id, 1, DEADLINE, 2, minutes, 0);
    }

    private Allocation session(long id, long task, int hour, int minute, int duration) {
        LocalDateTime start = MONDAY.atTime(hour, minute);
        return new Allocation(id, task, start, start.plusMinutes(duration), false, false);
    }

    private PlanningSnapshot snapshot(List<TaskDemand> tasks, List<Interval> busy, List<Allocation> protectedSessions,
            int cap) {
        return new PlanningSnapshot(1, MONDAY, CUTOFF, ZoneId.of("Asia/Ho_Chi_Minh"), "W5-1", cap,
                60, "ANY", busy, tasks, protectedSessions);
    }

    private boolean has(PlanningEngine.Result result, String code) {
        return result.violations().stream().anyMatch(f -> f.code().equals(code));
    }

    @Test
    void deterministicAndRevalidatedWithReservationAndDeadlineEquality() {
        TaskDemand task = new TaskDemand(1, 1, MONDAY.atTime(9, 0), 1, 120, 60);
        PlanningSnapshot s = snapshot(List.of(task), List.of(), List.of(), 120);
        var first = PlanningEngine.generate(s);
        assertTrue(first.valid());
        assertEquals(first, PlanningEngine.generate(s));
        assertEquals(1, first.allocations().size());
        assertEquals(MONDAY.atTime(9, 0), first.allocations().getFirst().end());
        assertTrue(PlanningEngine.validate(s, first.allocations()).valid());
    }

    @Test
    void halfOpenBusyAdjacentAndBreakBoundary() {
        var s = snapshot(List.of(task(1, 120)), List.of(new Interval(MONDAY.atTime(9, 0), MONDAY.atTime(10, 0))),
                List.of(), 120);
        assertFalse(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 0, 60))), "UNAVAILABLE"));
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 30, 60))), "UNAVAILABLE"));
        var noBusy = snapshot(List.of(task(1, 120)), List.of(), List.of(), 120);
        assertFalse(has(PlanningEngine.validate(noBusy, List.of(session(1, 1, 8, 0, 60),
                session(2, 1, 9, 15, 60))), "BREAK_OR_OVERLAP"));
        assertTrue(has(PlanningEngine.validate(noBusy, List.of(session(1, 1, 8, 0, 60),
                session(2, 1, 9, 14, 60))), "BREAK_OR_OVERLAP"));
    }

    @Test
    void capsDurationDeadlineOwnerAndReservationEnforced() {
        var s = snapshot(List.of(new TaskDemand(1, 1, DEADLINE, 1, 100, 30),
                new TaskDemand(2, 2, DEADLINE, 1, 100, 0)), List.of(), List.of(), 60);
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 0, 71))), "DAILY_CAP"));
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 0, 71))), "DEMAND_EXCEEDED"));
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 0, 29))), "DURATION_OR_ALIGNMENT"));
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 1, 17, 31, 30))), "DEADLINE"));
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 2, 8, 0, 30))), "INELIGIBLE_TASK"));
    }

    @Test
    void historyIsExactEvenIfTaskRemovedOrCapacityReduced() {
        Allocation historical = session(50, 99, 8, 0, 90);
        var s = snapshot(List.of(task(1, 60)), List.of(new Interval(MONDAY.atTime(8, 0), MONDAY.atTime(10, 0))),
                List.of(historical), 60);
        var generated = PlanningEngine.generate(s);
        assertTrue(generated.valid());
        assertEquals(List.of(historical), generated.allocations());
        assertTrue(has(PlanningEngine.validate(s, List.of()), "PROTECTED_CHANGED"));
        assertTrue(has(PlanningEngine.validate(s, List.of(historical, session(51, 1, 10, 0, 30))), "DAILY_CAP"));
    }

    @Test
    void ongoingUncheckedReservesRemainingButCheckinDoesNot() {
        Allocation ongoing = session(50, 1, 8, 0, 60);
        var s = snapshot(List.of(task(1, 60)), List.of(), List.of(ongoing), 180);
        var generated = PlanningEngine.generate(s);
        assertTrue(generated.valid());
        assertEquals(List.of(ongoing), generated.allocations());
        assertTrue(has(PlanningEngine.validate(s, List.of(ongoing, session(51, 1, 9, 15, 30))),
                "DEMAND_EXCEEDED"));
        Allocation checked = new Allocation(50, 1, ongoing.start(), ongoing.end(), false, true);
        var checkedSnapshot = snapshot(List.of(task(1, 60)), List.of(), List.of(checked), 180);
        assertTrue(PlanningEngine.generate(checkedSnapshot).allocations().size() > 1);
    }

    @Test
    void futurePinConflictFailsClosed() {
        Allocation pin = new Allocation(1, 1, MONDAY.atTime(10, 0), MONDAY.atTime(11, 0), true, false);
        var s = snapshot(List.of(task(1, 60)), List.of(new Interval(MONDAY.atTime(10, 0), MONDAY.atTime(11, 0))),
                List.of(pin), 120);
        var result = PlanningEngine.generate(s);
        assertFalse(result.valid());
        assertTrue(result.allocations().isEmpty());
        assertTrue(has(result, "UNAVAILABLE"));
    }

    @Test
    void priorityAndWarningsAreDistinct() {
        TaskDemand later = new TaskDemand(2, 1, DEADLINE.plusDays(1), 10, 60, 0);
        var s = snapshot(List.of(later, task(1, 60)), List.of(), List.of(), 60);
        assertTrue(has(PlanningEngine.validate(s, List.of(session(2, 2, 8, 0, 60))), "PRIORITY_BELOW_FALLBACK"));
        assertEquals(1, PlanningEngine.generate(s).allocations().getFirst().taskId());
        assertEquals("NO_ELIGIBLE_TASKS", PlanningEngine.generate(snapshot(List.of(), List.of(), List.of(), 60))
                .warnings().getFirst().code());
        var shortTask = snapshot(List.of(task(1, 20)), List.of(), List.of(), 60);
        var codes = PlanningEngine.generate(shortTask).warnings().stream().map(PlanningEngine.Finding::code).toList();
        assertTrue(codes.contains("NO_CAPACITY"));
        assertTrue(codes.contains("RESIDUAL_BELOW_MINIMUM"));
    }

    @Test
    void durationAlignmentAndDateBoundaries() {
        var s = snapshot(List.of(task(1, 500)), List.of(), List.of(), 720);
        for (int minutes : List.of(30, 180)) {
            assertFalse(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 0, minutes))),
                    "DURATION_OR_ALIGNMENT"));
        }
        assertTrue(has(PlanningEngine.validate(s, List.of(session(1, 1, 8, 0, 181))),
                "DURATION_OR_ALIGNMENT"));
        var start = MONDAY.atTime(8, 0, 1);
        assertTrue(has(PlanningEngine.validate(s, List.of(new Allocation(1, 1, start, start.plusHours(1),
                false, false))), "DURATION_OR_ALIGNMENT"));
        start = MONDAY.atTime(23, 45);
        assertTrue(has(PlanningEngine.validate(s, List.of(new Allocation(1, 1, start, start.plusMinutes(30),
                false, false))), "DAY_OR_WEEK"));
        start = MONDAY.minusDays(1).atTime(9, 0);
        assertTrue(has(PlanningEngine.validate(s, List.of(new Allocation(1, 1, start, start.plusMinutes(30),
                false, false))), "DAY_OR_WEEK"));
    }

    @Test
    void splitLargeDemandAvoidsShortResidualAndHonorsDailyBreak() {
        var s = new PlanningSnapshot(1, MONDAY, CUTOFF, ZoneId.of("Asia/Ho_Chi_Minh"), "v1", 720,
                180, "ANY", List.of(), List.of(task(1, 200)), List.of());
        var result = PlanningEngine.generate(s);
        assertTrue(result.valid());
        assertEquals(2, result.allocations().size());
        assertEquals(200, result.allocations().stream()
                .mapToInt(a -> (int) java.time.Duration.between(a.start(), a.end()).toMinutes()).sum());
        assertTrue(result.allocations().stream().allMatch(a ->
                java.time.Duration.between(a.start(), a.end()).toMinutes() >= 30));
    }

    @Test
    void tieBreakAndFullyUnavailableWeek() {
        var s = snapshot(List.of(new TaskDemand(3, 1, DEADLINE, 2, 60, 0),
                new TaskDemand(1, 1, DEADLINE, 1, 60, 0), new TaskDemand(2, 1, DEADLINE, 2, 60, 0)),
                List.of(), List.of(), 60);
        assertEquals(2, PlanningEngine.generate(s).allocations().getFirst().taskId());
        var busy = new Interval(MONDAY.atStartOfDay(), MONDAY.plusDays(7).atStartOfDay());
        var unavailable = snapshot(List.of(task(1, 60)), List.of(busy), List.of(), 120);
        assertTrue(PlanningEngine.generate(unavailable).warnings().stream()
                .anyMatch(finding -> finding.code().equals("NO_CAPACITY")));
    }

    @Test
    void generatedCorpusAlwaysValidAndDeterministic() {
        for (int minutes = 20; minutes <= 360; minutes += 17) {
            var busy = new Interval(MONDAY.atTime(10, 0), MONDAY.atTime(11, 0));
            var s = snapshot(List.of(task(1, minutes)), List.of(busy), List.of(), 300);
            var result = PlanningEngine.generate(s);
            assertTrue(result.valid(), "minutes=" + minutes);
            assertEquals(result, PlanningEngine.generate(s));
            assertTrue(PlanningEngine.validate(s, result.allocations()).valid());
        }
    }

    @Test
    void timezoneAmbiguityFailsAndCollectionsAreDefensive() {
        LocalDate monday = LocalDate.of(2026, 10, 26);
        LocalDateTime start = LocalDateTime.of(2026, 11, 1, 1, 0);
        TaskDemand task = new TaskDemand(1, 1, start.plusHours(3), 1, 60, 0);
        var mutable = new java.util.ArrayList<>(List.of(task));
        var s = new PlanningSnapshot(1, monday, monday.atStartOfDay(), ZoneId.of("America/New_York"), "test",
                120, 60, "ANY", List.of(), mutable, List.of());
        mutable.clear();
        assertEquals(1, s.tasks().size());
        var a = new Allocation(1, 1, start, start.plusHours(1), false, false);
        assertTrue(has(PlanningEngine.validate(s, List.of(a)), "ZONE_TRANSITION"));
    }
}
