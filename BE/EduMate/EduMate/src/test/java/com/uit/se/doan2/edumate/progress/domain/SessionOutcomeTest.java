package com.uit.se.doan2.edumate.progress.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SessionOutcomeTest {
    @Test
    void derivesCompletedAndMissedMinutesAndRejectsContradictions() {
        assertEquals(60, SessionOutcome.COMPLETED.actualMinutes(60, null));
        assertEquals(60, SessionOutcome.COMPLETED.actualMinutes(60, 60));
        assertEquals(0, SessionOutcome.MISSED.actualMinutes(60, null));
        assertEquals(0, SessionOutcome.MISSED.actualMinutes(60, 0));
        assertThrows(IllegalArgumentException.class, () -> SessionOutcome.COMPLETED.actualMinutes(60, 59));
        assertThrows(IllegalArgumentException.class, () -> SessionOutcome.MISSED.actualMinutes(60, 1));
    }

    @Test
    void partialActualMustBePresentAndStrictlyBelowTheScheduledDuration() {
        assertThrows(IllegalArgumentException.class, () -> SessionOutcome.PARTIALLY_COMPLETED.actualMinutes(60, null));
        assertThrows(IllegalArgumentException.class, () -> SessionOutcome.PARTIALLY_COMPLETED.actualMinutes(60, 0));
        assertEquals(1, SessionOutcome.PARTIALLY_COMPLETED.actualMinutes(60, 1));
        assertEquals(59, SessionOutcome.PARTIALLY_COMPLETED.actualMinutes(60, 59));
        assertThrows(IllegalArgumentException.class, () -> SessionOutcome.PARTIALLY_COMPLETED.actualMinutes(60, 60));
    }
}
