package com.uit.se.doan2.edumate.task.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;


class AcademicTaskTest {
    private final Instant deadline = Instant.parse("2027-01-01T12:00:00Z");

    @Test
    void effortAndDeadlineProjection() {
        AcademicTask task =
                new AcademicTask(1, 2, "Assignment", "ASSIGNMENT", deadline, 120, (byte) 35);
        assertThat(task.getRemainingMinutes()).isEqualTo(120);
        assertThat(task.status(deadline)).isEqualTo("PENDING");
        assertThat(task.status(deadline.plusNanos(1))).isEqualTo("OVERDUE");
        task.update(2, "Assignment", "ASSIGNMENT", deadline, 90, (byte) 35);
        assertThat(task.getRemainingMinutes()).isEqualTo(90);
        task.complete(deadline);
        assertThat(task.getRemainingMinutes()).isZero();
        assertThat(task.status(deadline.plusSeconds(1))).isEqualTo("COMPLETED");
        assertThatThrownBy(() -> task.complete(deadline)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void archiveRetainsEffortAndPreventsMutation() {
        AcademicTask task = new AcademicTask(1, 2, "Project", "PROJECT", deadline, 120, (byte) 10);
        task.archive(deadline);
        assertThat(task.getRemainingMinutes()).isEqualTo(120);
        assertThat(task.getCompletedAt()).isNull();
        assertThatThrownBy(() -> task.complete(deadline)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> task.update(2, "Other", "OTHER", deadline, 120, (byte) 10))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
