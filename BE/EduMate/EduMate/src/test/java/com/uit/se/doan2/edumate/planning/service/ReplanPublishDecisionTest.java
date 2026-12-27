package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;

class ReplanPublishDecisionTest {
    @Test
    void unmatchedSlotCannotInheritAnAuditFromTheSameTime() {
        // White box: a real snapshot protects a row at cutoff. Force it out of both identity pools.
        var week = LocalDate.of(2026, 12, 14);
        var start = week.atTime(9, 0);
        var task = new PlanningSnapshot.TaskDemand(1, 1, week.atTime(12, 0), 5, 60, 0);
        var snapshot = new PlanningSnapshot(1, week, start, ZoneOffset.UTC,
                "W5-1", 240, 60, "ANY", List.of(), List.of(task), List.of());
        var old = new PlanSession(1, 2, 3, 4, 1, start.toInstant(ZoneOffset.UTC),
                start.plusHours(1).toInstant(ZoneOffset.UTC), false, "AI", null, 41L,
                week.atStartOfDay().toInstant(ZoneOffset.UTC));
        var slot = new PlanningSnapshot.Allocation(9, 1, start, start.plusHours(1), false, false);
        var candidate = new PlanningProvider.Result(List.of(slot), "AI");
        var validation = PlanningEngine.validate(snapshot, candidate.allocations());
        assertThat(validation.valid()).isTrue();
        assertThat(ReplanPublishDecision.evaluate(List.of(old), snapshot, candidate, validation).outcome())
                .isEqualTo("CHANGED");
    }

    @Test
    void rejectsEmptyReplanAgainstFeasibleDemandAndPreservesDestructivePrecedence() {
        var week = LocalDate.of(2026, 12, 14);
        var task = new PlanningSnapshot.TaskDemand(1, 1, week.atTime(12, 0), 5, 60, 0);
        var snapshot = new PlanningSnapshot(1, week, week.atTime(8, 0), ZoneOffset.UTC,
                "W5-1", 240, 60, "ANY", List.of(), List.of(task), List.of());
        var candidate = new PlanningProvider.Result(List.of(), "RULE_BASED");
        var validation = PlanningEngine.validate(snapshot, candidate.allocations());
        assertThat(validation.valid()).isFalse();
        assertThat(validation.violations()).extracting(PlanningEngine.Finding::code)
                .containsExactly("PRIORITY_BELOW_FALLBACK");
        assertThat(ReplanPublishDecision.invalidOutcome(true, List.of(), snapshot, candidate, validation))
                .isEqualTo("EMPTY_DRAFT");
        var old = new PlanSession(1, 2, 3, 4, 1, week.atTime(9, 0).toInstant(ZoneOffset.UTC),
                week.atTime(10, 0).toInstant(ZoneOffset.UTC), false, "RULE_BASED", null, null,
                week.atStartOfDay().toInstant(ZoneOffset.UTC));
        assertThat(ReplanPublishDecision.invalidOutcome(true, List.of(old), snapshot, candidate, validation))
                .isEqualTo("DESTRUCTIVE_ZERO_ALLOCATION");
        assertThat(ReplanPublishDecision.invalidOutcome(false, List.of(), snapshot, candidate, validation)).isNull();
        var invalid = new PlanningSnapshot.Allocation(8, 999, week.atTime(9, 0), week.atTime(10, 0), false, false);
        var invalidCandidate = new PlanningProvider.Result(List.of(invalid), "RULE_BASED");
        var invalidValidation = PlanningEngine.validate(snapshot, invalidCandidate.allocations());
        assertThat(invalidValidation.valid()).isFalse();
        assertThat(ReplanPublishDecision.invalidOutcome(true, List.of(), snapshot, invalidCandidate,
                invalidValidation)).isNull();
    }
    @Test void noChangeRecognizesProtectedSecondDstOffset() {
        var zone = java.time.ZoneId.of("America/New_York");
        var start = java.time.Instant.parse("2026-11-01T06:00:00Z");
        var end = java.time.Instant.parse("2026-11-01T06:30:00Z");
        var now = java.time.Instant.parse("2026-11-01T07:00:00Z");
        var old = new PlanSession(1, 2, 3, 4, 1, start, end, false, "AI", null, null, now);
    var allocation =
        new PlanningSnapshot.Allocation(
            4,
            1,
            java.time.LocalDateTime.ofInstant(start, zone),
            java.time.LocalDateTime.ofInstant(end, zone),
            false,
            true);
        var snapshot = new PlanningSnapshot(1, LocalDate.of(2026, 10, 26),
                java.time.LocalDateTime.ofInstant(now, zone), zone, "W5-1", 240, 60, "ANY",
                List.of(), List.of(), List.of(allocation));
        var candidate = new PlanningProvider.Result(List.of(allocation), "RULE_BASED");
        var validation = PlanningEngine.validate(snapshot, candidate.allocations());
        assertThat(validation.valid()).isTrue();
        assertThat(ReplanPublishDecision.evaluate(List.of(old), snapshot, candidate, validation).outcome())
                .isEqualTo("NO_CHANGE");
    }
}
