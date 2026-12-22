package com.uit.se.doan2.edumate.progress.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.progress.domain.SessionCheckIn;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;

class WeeklyProgressFactsTest {
    private static final Instant END = Instant.parse("2026-12-14T09:00:00Z");

    @Test
    void countsEligibleLogicalSessionsAndPreservesTheirAllocationIdentity() {
        var facts = WeeklyProgressFacts.from(
                List.of(allocation(1L, 11L), allocation(1L, 21L), allocation(2L, 12L),
                        allocation(3L, 13L), allocation(4L, 14L), allocation(5L, 15L)),
                List.of(checkIn(1L, SessionOutcome.COMPLETED, 30), checkIn(2L, SessionOutcome.COMPLETED, 30),
                        checkIn(3L, SessionOutcome.MISSED, 0), checkIn(4L, SessionOutcome.PARTIALLY_COMPLETED, 12),
                        checkIn(6L, SessionOutcome.COMPLETED, 30)), END);

        assertEquals(Map.of(1L, 11L, 2L, 12L, 3L, 13L, 4L, 14L, 5L, 15L), facts.eligibleAllocations());
        assertEquals(2, facts.completedCount());
        assertEquals(5, facts.eligibleSessionCount());
        assertEquals(0.4, facts.completionRate());
        assertEquals(12, facts.partialActualMinutes());
        assertEquals(1, facts.missedCount());
    }

    @Test
    void earlyCompletionDoesNotCreateDenominatorBeforeAnEligibleEnd() {
        var facts = WeeklyProgressFacts.from(List.of(allocation(6L, 16L)),
                List.of(checkIn(6L, SessionOutcome.COMPLETED, 30)), END.minusSeconds(1));
        assertEquals(0, facts.completedCount());
        assertNull(facts.completionRate());
    }

    private static PlanSession allocation(long logicalId, long allocationId) {
        var result = mock(PlanSession.class);
        when(result.getId()).thenReturn(allocationId);
        when(result.getLogicalSessionId()).thenReturn(logicalId);
        when(result.getEndAt()).thenReturn(END);
        return result;
    }

    private static SessionCheckIn checkIn(long logicalId, SessionOutcome outcome, int actualMinutes) {
        var result = mock(SessionCheckIn.class);
        when(result.getLogicalSessionId()).thenReturn(logicalId);
        when(result.getOutcome()).thenReturn(outcome);
        when(result.getActualMinutes()).thenReturn(actualMinutes);
        return result;
    }
}
