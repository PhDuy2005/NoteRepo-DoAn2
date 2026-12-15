package com.uit.se.doan2.edumate.task.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AcademicTaskBoundaryTest {
    private static final String TYPE = "PROJECT";
    private static final String TITLE = "Project";
    private static final Instant DEADLINE = Instant.parse("2027-01-01T12:00:00Z");

    @Test
    void realCreditProjectionWinsPendingButLosesToOverdueAndCompletion() {
        AcademicTask task = task(120, (byte) 35);
        // Synthetic domain fixture for the future credit integration; no production credit endpoint is introduced.
        ReflectionTestUtils.setField(task, "remainingMinutes", 30);
        assertThat(task.status(DEADLINE)).isEqualTo("IN_PROGRESS");
        assertThat(task.status(DEADLINE.plusNanos(1))).isEqualTo("OVERDUE");
        assertThatThrownBy(() -> task.update(2, TITLE, TYPE, DEADLINE, 150, (byte) 35))
                .isInstanceOf(IllegalStateException.class);
        assertThat(task.getEstimatedMinutes()).isEqualTo(120);
        assertThat(task.getRemainingMinutes()).isEqualTo(30);
        task.update(3, "Reassigned", TYPE, DEADLINE, 120, (byte) 50);
        assertThat(task.getCourseId()).isEqualTo(3);
        assertThat(task.getRemainingMinutes()).isEqualTo(30);
        task.complete(DEADLINE.plusSeconds(1));
        assertThat(task.status(DEADLINE.plusSeconds(2))).isEqualTo("COMPLETED");
        task.archive(DEADLINE.plusSeconds(3));
        assertThat(task.getCompletedAt()).isEqualTo(DEADLINE.plusSeconds(1));
        assertThat(task.getRemainingMinutes()).isZero();
    }

    @Test
    void domainRejectsInvalidEffortImportanceAndIdentityWithoutWeakeningBounds() {
        assertThat(task(1, (byte) 10).getRemainingMinutes()).isEqualTo(1);
        assertThat(task(Integer.MAX_VALUE, (byte) 50).getEstimatedMinutes()).isEqualTo(Integer.MAX_VALUE);
        assertThatThrownBy(() -> task(0, (byte) 35)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> task(-1, (byte) 35)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> task(60, (byte) 9)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> task(60, (byte) 51)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AcademicTask(0, 2, TITLE, TYPE, DEADLINE, 60, (byte) 35))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AcademicTask(1, 0, TITLE, TYPE, DEADLINE, 60, (byte) 35))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AcademicTask(1, 2, " ", TYPE, DEADLINE, 60, (byte) 35))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AcademicTask(1, 2, TITLE, "UNKNOWN", DEADLINE, 60, (byte) 35))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private AcademicTask task(int minutes, byte importance) {
        return new AcademicTask(1, 2, TITLE, TYPE, DEADLINE, minutes, importance);
    }
}
