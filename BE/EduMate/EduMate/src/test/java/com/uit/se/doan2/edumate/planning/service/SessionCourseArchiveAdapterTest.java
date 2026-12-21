package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanningSessionImpactRepository;

class SessionCourseArchiveAdapterTest {
  @Test
  void historyIsPreservedAndUnfinishedSessionsBlockAtCurrentTime() {
    var repository = mock(PlanningSessionImpactRepository.class);
    var historic = mock(PlanSession.class);
    var ongoing = mock(PlanSession.class);
    var future = mock(PlanSession.class);
    var now = Instant.parse("2026-12-16T10:00:00Z");
    when(historic.getEndAt()).thenReturn(now);
    when(ongoing.getEndAt()).thenReturn(now.plusSeconds(1));
    when(future.getEndAt()).thenReturn(now.plusSeconds(3600));
    when(ongoing.getId()).thenReturn(2L);
    when(future.getId()).thenReturn(3L);
    when(repository.activeForCourse(7L, 8L)).thenReturn(List.of(historic, ongoing, future));
    var adapter = new SessionCourseArchiveAdapter(repository, Clock.fixed(now, ZoneOffset.UTC));
    var result = adapter.read(7, 8);
    assertEquals(List.of(2L, 3L), result.affectedSessionIds());
    assertTrue(result.blocked());
    verify(repository).activeForCourse(7L, 8L);
    var later =
        new SessionCourseArchiveAdapter(
            repository, Clock.fixed(now.plusSeconds(3600), ZoneOffset.UTC));
    assertFalse(later.read(7, 8).blocked());
  }

  @Test
  void capabilityFollowsArchiveApplyFlag() {
    var repository = mock(PlanningSessionImpactRepository.class);
    var clock = Clock.fixed(Instant.parse("2026-12-16T10:00:00Z"), ZoneOffset.UTC);
    assertFalse(
        new SessionCourseArchiveAdapter(repository, clock, false).supportsIntegratedArchive());
    assertTrue(
        new SessionCourseArchiveAdapter(repository, clock, true).supportsIntegratedArchive());
  }
}
