package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

class PlanningRunReplanTest {
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    @Test void replayPrecedesMutableEligibilityAndBindsMode() {
        var runs = mock(PlanningRunRepository.class);
        var profiles = mock(StudentProfileRepository.class);
        var plans = mock(WeeklyStudyPlanRepository.class);
        var profile = mock(StudentProfile.class);
        var prior = mock(PlanningRun.class);
        when(profiles.findByOwnerForUpdate(1L)).thenReturn(Optional.of(profile));
        when(runs.findByOwnerIdAndIdempotencyKey(1L, "key")).thenReturn(Optional.of(prior));
        when(prior.getWeekStart()).thenReturn(WEEK);
        when(prior.getMode()).thenReturn("REPLAN");
        when(prior.getId()).thenReturn(42L);
        var service = new PlanningRunService(runs, profiles,
                mock(PlanningSnapshotService.class), Clock.fixed(NOW, ZoneOffset.UTC),
                mock(PlanningProvider.class), PlanningStrategyType.DETERMINISTIC);
        service.setPlans(plans);
        assertThat(service.create(1L, WEEK, "key", "REPLAN").runId()).isEqualTo(42L);
        assertThatThrownBy(() -> service.create(1L, WEEK, "key", "GENERATE"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getCode()).isEqualTo("IDEMPOTENCY_CONFLICT"));
        verifyNoInteractions(plans);
    }
    @Test void activePlanBlocksGenerateAndReplanSharesLane() {
        var runs = mock(PlanningRunRepository.class);
        var profiles = mock(StudentProfileRepository.class);
        var plans = mock(WeeklyStudyPlanRepository.class);
        var profile = mock(StudentProfile.class);
        var plan = mock(WeeklyStudyPlan.class);
        when(profiles.findByOwnerForUpdate(1L)).thenReturn(Optional.of(profile));
        when(profile.getTimezone()).thenReturn("UTC");
        when(plan.getActiveRevisionId()).thenReturn(9L);
        when(plans.findByOwnerIdAndWeekStart(1L, WEEK)).thenReturn(Optional.of(plan));
        when(runs.existsByOwnerIdAndWeekStartAndStatusInAndDeadlineAtAfter(
                1L, WEEK, List.of("QUEUED", "RUNNING"), NOW))
                .thenReturn(true);
        var service = new PlanningRunService(runs, profiles,
                mock(PlanningSnapshotService.class), Clock.fixed(NOW, ZoneOffset.UTC),
                mock(PlanningProvider.class), PlanningStrategyType.DETERMINISTIC);
        service.setPlans(plans);
        assertThatThrownBy(() -> service.create(1L, WEEK, "a", "GENERATE"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getCode()).isEqualTo("REPLAN_REQUIRED"));
        assertThatThrownBy(() -> service.create(1L, WEEK, "b", "REPLAN"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getCode()).isEqualTo("RUN_IN_PROGRESS"));
        verify(runs, never()).saveAndFlush(any());
    }
}
