package com.uit.se.doan2.edumate.planning.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Interval;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;

class PlanningEngineTrustedFlagsTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    private static final LocalDateTime CUTOFF = MONDAY.atTime(8, 0);

    private PlanningSnapshot snapshot(List<Allocation> protectedSessions) {
        return new PlanningSnapshot(1, MONDAY, CUTOFF, ZoneId.of("Asia/Ho_Chi_Minh"), "W5-1", 180,
                60, "ANY", List.of(), List.of(new TaskDemand(1, 1, MONDAY.atTime(18, 0), 1, 60, 0)),
                protectedSessions);
    }

    @Test
    void rejectsEachTrustedFlagOnNewProposal() {
        assertUntrusted(new Allocation(1, 1, MONDAY.atTime(9, 0), MONDAY.atTime(10, 0), true, false));
        assertUntrusted(new Allocation(1, 1, MONDAY.atTime(9, 0), MONDAY.atTime(10, 0), false, true));
        assertUntrusted(new Allocation(1, 1, MONDAY.atTime(9, 0), MONDAY.atTime(10, 0), true, true));
    }

    private void assertUntrusted(Allocation proposed) {
        var result = PlanningEngine.validate(snapshot(List.of()), List.of(proposed));
        assertFalse(result.valid());
        assertTrue(result.violations().stream().anyMatch(f -> f.code().equals("UNTRUSTED_SESSION_FLAGS")));
    }

    @Test
    void rejectsAlteredProtectedSessionWithSameId() {
        Allocation pinned = new Allocation(1, 1, MONDAY.atTime(9, 0), MONDAY.atTime(10, 0), true, false);
        Allocation altered = new Allocation(1, 1, MONDAY.atTime(9, 15), MONDAY.atTime(10, 15), true, false);
        var result = PlanningEngine.validate(snapshot(List.of(pinned)), List.of(altered));
        assertFalse(result.valid());
        assertTrue(result.violations().stream().anyMatch(f -> f.code().equals("UNTRUSTED_SESSION_FLAGS")));
    }

    @Test
    void acceptsSnapshotProtectedFrozenSessionsWithTrustedFlags() {
        Allocation pinned = new Allocation(1, 1, MONDAY.atTime(9, 0), MONDAY.atTime(10, 0), true, false);
        Allocation checkedIn = new Allocation(2, 1, MONDAY.atTime(10, 15), MONDAY.atTime(11, 15), false, true);
        var result = PlanningEngine.validate(snapshot(List.of(pinned, checkedIn)), List.of(pinned, checkedIn));
        assertTrue(result.valid(), () -> result.violations().toString());
    }

    @Test
    void preservesAnAuditedBusyPinOnlyForTheExactProtectedAllocation() {
        var start = MONDAY.atTime(9, 0);
        var end = MONDAY.atTime(10, 0);
        var pinned = new Allocation(1, 1, start, end, true, false);
        var snapshot = new PlanningSnapshot(1, MONDAY, CUTOFF, ZoneId.of("UTC"),
                PlanningEngine.RULES_VERSION, 180, 60, "ANY", List.of(new Interval(start, end)),
                List.of(new TaskDemand(1, 1, MONDAY.atTime(11, 0), 1, 60, 0)),
                List.of(pinned), Map.of(1L, 42L));
        var generated = PlanningEngine.generate(snapshot);
        assertTrue(generated.valid(), () -> generated.violations().toString());
        assertTrue(generated.allocations().contains(pinned));

        var moved = new Allocation(1, 1, start.plusMinutes(5), end.plusMinutes(5), true, false);
        var altered = PlanningEngine.validate(snapshot, List.of(moved));
        assertFalse(altered.valid());
        assertTrue(altered.violations().stream().anyMatch(f -> f.code().equals("UNAVAILABLE")));
    }
}
