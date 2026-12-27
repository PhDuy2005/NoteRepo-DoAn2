package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.repository.StudySessionRepository;

class ReplanIdentityTest {
    private static final String ANY_PERIOD = "ANY";

    private ReplanIdentity identity(StudySessionRepository repository, ManualSessionValidation validator) {
        var result = new ReplanIdentity(repository, validator);
        var origins = mock(ExplanationOrigin.class);
        when(origins.copy(any())).thenReturn(null);
        result.setExplanationOrigin(origins);
        return result;
    }
    @Test void pastTupleIsNotMatchedAsEditable() {
        var now = Instant.parse("2026-12-24T10:00:00Z");
        var start = now.minusSeconds(3600);
        var end = now.minusSeconds(1800);
        var past = new PlanSession(1, 2, 3, 40, 2, start, end, false, "AI", null, null, now);
        var candidate = new PlanningSnapshot.Allocation(40, 2, LocalDateTime.ofInstant(start, ZoneOffset.UTC),
                LocalDateTime.ofInstant(end, ZoneOffset.UTC), false, false);
        var snapshot = new PlanningSnapshot(1, LocalDate.of(2026, 12, 21),
                LocalDateTime.ofInstant(now, ZoneOffset.UTC), ZoneOffset.UTC, "v1", 480, 30, ANY_PERIOD,
                List.of(), List.of(), List.of());
        var repository = mock(StudySessionRepository.class);
        var generated = mock(StudySession.class);
        when(generated.getId()).thenReturn(100L);
        when(repository.saveAndFlush(any(StudySession.class))).thenReturn(generated);
    var rows =
        identity(repository, mock(ManualSessionValidation.class))
            .normalize(
                1,
                2,
                4,
                snapshot,
                List.of(candidate),
                "AI",
                List.of(past),
                now,
                java.util.Map.of(2L, now.plusSeconds(86400)));
        assertThat(rows).extracting(PlanSession::getLogicalSessionId).containsExactly(100L);
    }

    @Test void matchingConsumesEachBaseIdentityOnlyOnce() {
        var now = Instant.parse("2026-12-24T10:00:00Z");
        var start = now.plusSeconds(3600);
        var end = now.plusSeconds(5400);
        var first = new PlanSession(1, 2, 3, 50, 2, start, end, false, "AI", null, null, now);
        var second = new PlanSession(1, 2, 3, 90, 2, start, end, false, "AI", null, null, now);
        var allocation = new PlanningSnapshot.Allocation(999, 2, LocalDateTime.ofInstant(start, ZoneOffset.UTC),
                LocalDateTime.ofInstant(end, ZoneOffset.UTC), false, false);
        var snapshot = new PlanningSnapshot(1, LocalDate.of(2026, 12, 21),
                LocalDateTime.ofInstant(now, ZoneOffset.UTC), ZoneOffset.UTC, "v1", 480, 30, ANY_PERIOD,
                List.of(), List.of(), List.of());
        var repository = mock(StudySessionRepository.class);
        var generated = mock(StudySession.class);
        when(generated.getId()).thenReturn(100L);
        when(repository.saveAndFlush(any(StudySession.class))).thenReturn(generated);
    var rows =
        identity(repository, mock(ManualSessionValidation.class))
            .normalize(
                1,
                2,
                4,
                snapshot,
                List.of(allocation, allocation, allocation),
                "AI",
                List.of(second, first),
                now,
                java.util.Map.of(2L, now.plusSeconds(86400)));
        assertThat(rows).extracting(PlanSession::getLogicalSessionId).containsExactly(50L, 90L, 100L);
        var base = List.of(second, first);
        assertThat(ReplanIdentity.matchesPersisted(snapshot, base, rows, now)).isTrue();
        assertThat(ReplanIdentity.matchesPersisted(snapshot, base, List.of(rows.get(1)), now)).isFalse();
        assertThat(ReplanIdentity.matchesPersisted(snapshot, base, List.of(rows.getLast()), now)).isFalse();
        assertThat(ReplanIdentity.matchesPersisted(snapshot, base, List.of(rows.getFirst(), rows.getFirst()), now))
                .isFalse();
    }

    @Test void normalizedDraftCannotBorrowAnotherExactIdentityBusyOverride() {
        // Force a tie: W9-03 picks 50, but only 90 owns the live BUSY waiver.
        var week = LocalDate.of(2026, 12, 21);
        var start = week.atTime(10, 0);
        var end = start.plusHours(1);
        var now = week.atTime(8, 0).toInstant(ZoneOffset.UTC);
        var first = new PlanSession(1, 2, 3, 50, 2, start.toInstant(ZoneOffset.UTC), end.toInstant(ZoneOffset.UTC),
                false, "AI", null, null, now);
        var second = new PlanSession(1, 2, 3, 90, 2, first.getStartAt(), first.getEndAt(), false, "AI", null, 41L, now);
        var waiver = new PlanningSnapshot.Allocation(90, 2, start, end, false, false);
        var snapshot = new PlanningSnapshot(1, week, week.atTime(8, 0), ZoneOffset.UTC, "W5-1", 240, 60, ANY_PERIOD,
                List.of(new PlanningSnapshot.Interval(start, end)),
                List.of(new PlanningSnapshot.TaskDemand(2, 1, week.atTime(16, 0), 5, 60, 0)),
                List.of(), Map.of(), List.of(waiver));
        var candidate = List.of(new PlanningSnapshot.Allocation(999, 2, start, end, false, false));
        assertThat(PlanningEngine.validate(snapshot, candidate).valid()).isTrue();
        var base = List.of(second, first);
        var validator = mock(ManualSessionValidation.class);
        when(validator.copyOrigin(1, first)).thenReturn(null);
        var draft = identity(mock(StudySessionRepository.class), validator)
                .normalize(1, 2, 4, snapshot, candidate, "AI", base, now, Map.of());
        assertThat(draft).extracting(PlanSession::getLogicalSessionId).containsExactly(50L);
        assertThat(draft.getFirst().getOverrideOriginAllocationId()).isNull();
        var live = new PlanningSnapshotService.Result(1, 3L, List.of(), snapshot);
        assertThatThrownBy(() -> ReplanBaseValidation.verifyDraft(live, base, Map.of(90L, 41L), draft))
                .isInstanceOf(IllegalStateException.class).hasMessage("Invalid normalized replan draft");
    }

    @Test void preservesProtectedProvenanceAndSelectsSmallestExactMatch() {
        var now = Instant.parse("2026-12-24T10:00:00Z");
        var zone = ZoneOffset.UTC;
        var past = new PlanSession(1, 2, 3, 40, 1, now.minusSeconds(3600), now.minusSeconds(1800), false,
                "MANUAL", "{\"origin\":1}", 11L, now.minusSeconds(7200));
        var late = new PlanSession(1, 2, 3, 90, 2, now.plusSeconds(3600), now.plusSeconds(5400), false,
                "AI", null, null, now);
        var early = new PlanSession(1, 2, 3, 50, 2, now.plusSeconds(3600), now.plusSeconds(5400), false,
                "RULE_BASED", null, null, now);
        var protectedAllocation = new PlanningSnapshot.Allocation(40, 1,
                LocalDateTime.ofInstant(past.getStartAt(), zone),
                LocalDateTime.ofInstant(past.getEndAt(), zone), false, true);
        var future = new PlanningSnapshot.Allocation(999, 2, LocalDateTime.ofInstant(late.getStartAt(), zone),
                LocalDateTime.ofInstant(late.getEndAt(), zone), false, false);
        var snapshot = new PlanningSnapshot(1, LocalDate.of(2026, 12, 21), LocalDateTime.ofInstant(now, zone), zone,
                "v1", 480, 30, ANY_PERIOD, List.of(), List.of(), List.of(protectedAllocation));
        var validator = mock(ManualSessionValidation.class);
        when(validator.copyOrigin(1, past)).thenReturn(11L);
    var rows =
        identity(mock(StudySessionRepository.class), validator)
            .normalize(
                1,
                2,
                4,
                snapshot,
                List.of(future, protectedAllocation),
                "AI",
                List.of(late, past, early),
                now,
                java.util.Map.of());
        assertThat(rows).extracting(PlanSession::getLogicalSessionId).containsExactly(40L, 50L);
        assertThat(rows.getFirst().getSource()).isEqualTo("MANUAL");
        assertThat(rows.getFirst().getReasonFacts()).isEqualTo("{\"origin\":1}");
        assertThat(rows.getFirst().getOverrideOriginAllocationId()).isEqualTo(11L);
        assertThat(rows.get(1).getSource()).isEqualTo("RULE_BASED");
    }
    @Test void historicalProtectedSlotKeepsSecondDstOffset() {
        var zone = java.time.ZoneId.of("America/New_York");
        var start = Instant.parse("2026-11-01T06:00:00Z");
        var end = Instant.parse("2026-11-01T06:30:00Z");
        var now = Instant.parse("2026-11-01T07:00:00Z");
        var original = new PlanSession(1, 2, 3, 40, 1, start, end, false, "AI", null, null, now);
        var allocation = new PlanningSnapshot.Allocation(40, 1,
                LocalDateTime.ofInstant(start, zone), LocalDateTime.ofInstant(end, zone), false, true);
        var snapshot = new PlanningSnapshot(1, LocalDate.of(2026, 10, 26), LocalDateTime.ofInstant(now, zone),
                zone, "v1", 480, 30, ANY_PERIOD, List.of(), List.of(), List.of(allocation));
    var rows =
        identity(mock(StudySessionRepository.class), mock(ManualSessionValidation.class))
            .normalize(
                1,
                2,
                4,
                snapshot,
                List.of(allocation),
                "AI",
                List.of(original),
                now,
                java.util.Map.of());
        assertThat(rows.getFirst().getStartAt()).isEqualTo(start);
        assertThat(rows.getFirst().getEndAt()).isEqualTo(end);
    }
}
