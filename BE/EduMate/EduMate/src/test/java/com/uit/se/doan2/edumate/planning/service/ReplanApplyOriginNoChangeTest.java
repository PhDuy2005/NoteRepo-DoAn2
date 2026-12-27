package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;

class ReplanApplyOriginNoChangeTest {
    @Test
    void implicitAndExplicitSameAuditAreNoChange() {
        var now = Instant.parse("2026-12-25T09:00:00Z");
        var old = row(41, null, now);
        var copy = row(52, 41L, now);
        var validator = mock(ManualSessionValidation.class);
        when(validator.copyOrigin(1, old)).thenReturn(41L);
        when(validator.copyOrigin(1, copy)).thenReturn(41L);
        var apply = new ReplanApplyValidation(mock(PlanSessionRepository.class), Clock.systemUTC(), validator);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(apply, "validateChange",
                List.of(old), List.of(copy), now))
                .isInstanceOfSatisfying(AppException.class, failure ->
                        org.assertj.core.api.Assertions.assertThat(failure.getCode()).isEqualTo("NO_CHANGE"));
    }

    private static PlanSession row(long id, Long origin, Instant now) {
        var row = mock(PlanSession.class);
        when(row.getId()).thenReturn(id);
        when(row.getOwnerId()).thenReturn(1L);
        when(row.getTaskId()).thenReturn(5L);
        when(row.getStartAt()).thenReturn(now.plusSeconds(3600));
        when(row.getEndAt()).thenReturn(now.plusSeconds(5400));
        when(row.getOverrideOriginAllocationId()).thenReturn(origin);
        return row;
    }
}
