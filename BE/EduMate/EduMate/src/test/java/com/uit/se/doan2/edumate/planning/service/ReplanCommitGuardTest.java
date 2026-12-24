package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ReplanCommitGuardTest {
    @Test
    void commitAtWeekEndIsRejectedAndEarlierCommitAllowed() {
        var end = Instant.parse("2026-12-28T00:00:00Z");
        TransactionSynchronizationManager.initSynchronization();
        try {
            PlanningCommandService.guardReplanCommit(Clock.fixed(end.minusNanos(1), ZoneOffset.UTC), end);
            assertThatCode(() -> TransactionSynchronizationManager.getSynchronizations().getFirst()
                    .beforeCommit(false)).doesNotThrowAnyException();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.initSynchronization();
        try {
            PlanningCommandService.guardReplanCommit(Clock.fixed(end, ZoneOffset.UTC), end);
            assertThatThrownBy(() -> TransactionSynchronizationManager.getSynchronizations().getFirst()
                    .beforeCommit(false)).hasMessageContaining("REPLAN_WINDOW_CLOSED");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
