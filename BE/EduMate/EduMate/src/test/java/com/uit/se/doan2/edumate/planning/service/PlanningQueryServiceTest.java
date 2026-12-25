package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.WeeklyStudyPlan;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanWarningRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

class PlanningQueryServiceTest {
  @Test
  void diffUsesStableIdentityAndActiveRevisionIsNotStale() {
    var plans = mock(WeeklyStudyPlanRepository.class);
    var revisions = mock(PlanRevisionRepository.class);
    var sessions = mock(PlanSessionRepository.class);
    var warnings = mock(PlanWarningRepository.class);
    var profiles = mock(StudentProfileRepository.class);
    var checkIns = mock(CheckedInSessions.class);
    var profile = mock(StudentProfile.class);
    var plan = mock(WeeklyStudyPlan.class);
    var revision = mock(PlanRevision.class);
    when(profiles.findById(1L)).thenReturn(Optional.of(profile));
    when(profile.getInputVersion()).thenReturn(5L);
    when(plans.findByOwnerIdAndId(1L, 2L)).thenReturn(Optional.of(plan));
    when(plan.getWeekStart()).thenReturn(LocalDate.of(2026, 12, 14));
    when(revisions.findByOwnerIdAndPlanIdAndId(1L, 2L, 4L)).thenReturn(Optional.of(revision));
    when(revision.getState()).thenReturn("ACTIVE");
    when(revision.getZoneId()).thenReturn("Asia/Ho_Chi_Minh");
    when(revision.getInputVersion()).thenReturn(4L);
    when(revision.getBaseActiveRevisionId()).thenReturn(3L);
    PlanSession oldMove = allocation(10, 50, "2026-12-14T09:00:00Z");
    PlanSession newMove = allocation(10, 50, "2026-12-14T10:00:00Z");
    PlanSession oldTask = allocation(11, 51, "2026-12-14T11:00:00Z");
    PlanSession newTask = allocation(11, 52, "2026-12-14T11:00:00Z");
    when(sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(1L, 2L, 3L))
        .thenReturn(List.of(oldMove, oldTask));
    when(sessions.findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(1L, 2L, 4L))
        .thenReturn(List.of(newMove, newTask));
    when(checkIns.allocationSummaries(1L, 4L))
        .thenReturn(Map.of(110L, new CheckedInSessions.Summary("COMPLETED", 30)));
    var clock = Clock.fixed(Instant.parse("2026-12-14T12:00:00Z"), ZoneOffset.UTC);
    var service =
        new PlanningQueryService(
            plans,
            revisions,
            sessions,
            warnings,
            profiles,
            checkIns,
            new ObjectMapper(),
            clock,
            mock(ReplanSignals.class));
    var result = (PlanningQueryService.Revision) service.revision(1, 2, 4).body();
    assertThat(result.stale()).isFalse();
    assertThat(result.sessions().getFirst().checkIn().outcome()).isEqualTo("COMPLETED");
    assertThat(result.diff().moved()).containsExactly(10L);
    assertThat(result.diff().added()).containsExactly(11L);
    assertThat(result.diff().removed()).containsExactly(11L);
    assertThat(result.diff().unchanged()).isEmpty();
  }

  @Test
  void explanationUsesOwnerScopedOriginAndFailsClosedForMissingFacts() {
    var plans = mock(WeeklyStudyPlanRepository.class);
    var revisions = mock(PlanRevisionRepository.class);
    var sessions = mock(PlanSessionRepository.class);
    var profiles = mock(StudentProfileRepository.class);
    var profile = mock(StudentProfile.class);
    var revision = mock(PlanRevision.class);
    var row = mock(PlanSession.class);
    when(profile.getInputVersion()).thenReturn(7L);
    when(profiles.findById(1L)).thenReturn(Optional.of(profile));
    when(plans.findByOwnerIdAndId(1L, 2L)).thenReturn(Optional.of(mock(WeeklyStudyPlan.class)));
    when(revisions.findByOwnerIdAndPlanIdAndId(1L, 2L, 3L)).thenReturn(Optional.of(revision));
    when(revision.getSource()).thenReturn("MANUAL_DRAFT");
    when(sessions.findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(1L, 2L, 3L, 4L))
        .thenReturn(Optional.of(row));
    var service =
        new PlanningQueryService(
            plans,
            revisions,
            sessions,
            mock(PlanWarningRepository.class),
            profiles,
            mock(CheckedInSessions.class),
            new ObjectMapper(),
            Clock.systemUTC(),
            mock(ReplanSignals.class));
    var result = service.explanation(1, 2, 3, 4);
    assertThat(result.version()).isEqualTo(7);
    var data = (PlanningQueryService.Explanation) result.body();
    assertThat(data.status()).isEqualTo("INSUFFICIENT_EVIDENCE");
    assertThat(data.text()).isNull();
    assertThat(data.factors()).isEmpty();
    org.mockito.Mockito.verify(sessions)
        .findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(1L, 2L, 3L, 4L);
  }

  @Test
  void explanationRequiresProfileBeforeLookingUpResources() {
    var plans = mock(WeeklyStudyPlanRepository.class);
    var profiles = mock(StudentProfileRepository.class);
    var service =
        new PlanningQueryService(
            plans,
            mock(PlanRevisionRepository.class),
            mock(PlanSessionRepository.class),
            mock(PlanWarningRepository.class),
            profiles,
            mock(CheckedInSessions.class),
            new ObjectMapper(),
            Clock.systemUTC(),
            mock(ReplanSignals.class));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.explanation(1, 2, 3, 4))
        .isInstanceOf(com.uit.se.doan2.edumate.common.error.AppException.class)
        .hasMessage("Profile required");
    org.mockito.Mockito.verifyNoInteractions(plans);
  }

  private PlanSession allocation(long id, long task, String start) {
    var value = mock(PlanSession.class);
    when(value.getId()).thenReturn(id + 100);
    when(value.getLogicalSessionId()).thenReturn(id);
    when(value.getTaskId()).thenReturn(task);
    when(value.getStartAt()).thenReturn(Instant.parse(start));
    when(value.getEndAt()).thenReturn(Instant.parse(start).plusSeconds(1800));
    return value;
  }
}
