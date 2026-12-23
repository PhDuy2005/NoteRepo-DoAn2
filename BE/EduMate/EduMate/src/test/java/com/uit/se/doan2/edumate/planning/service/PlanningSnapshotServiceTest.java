package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanningSessionImpactRepository;
import com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;
import com.uit.se.doan2.edumate.task.domain.AcademicTask;
import com.uit.se.doan2.edumate.task.repository.AcademicTaskRepository;

class PlanningSnapshotServiceTest {
    @Test void protectsHistoryAndReservesOtherWeekWithoutChangingTask() {
        var profiles = mock(StudentProfileRepository.class);
        var blocks = mock(BusyBlockRepository.class);
        var tasks = mock(AcademicTaskRepository.class);
        var sessions = mock(PlanningSessionImpactRepository.class);
        var plans = mock(WeeklyStudyPlanRepository.class);
        var checkIns = mock(CheckedInSessions.class);
        var profile = mock(StudentProfile.class);
        when(profiles.findByOwnerForUpdate(7L)).thenReturn(Optional.of(profile));
        when(profile.getTimezone()).thenReturn("Asia/Ho_Chi_Minh");
        when(profile.getSleepStartMinute()).thenReturn((short) 1380);
        when(profile.getWakeMinute()).thenReturn((short) 420);
        when(profile.getMaxDailyMinutes()).thenReturn((short) 240);
        when(profile.getTargetSessionMinutes()).thenReturn((short) 60);
        when(profile.getPreferredPeriod()).thenReturn("MORNING");
        var task = mock(AcademicTask.class);
        when(task.getId()).thenReturn(10L);
        when(task.getDeadlineAt()).thenReturn(Instant.parse("2026-12-30T10:00:00Z"));
        when(task.getRemainingMinutes()).thenReturn(120);
        when(tasks.findByOwnerIdAndArchivedAtIsNullAndCompletedAtIsNull(7L)).thenReturn(List.of(task));
        var past = session(1, 11, Instant.parse("2026-12-16T08:00:00Z"), Instant.parse("2026-12-16T09:00:00Z"));
        var future = session(2, 12, Instant.parse("2026-12-22T08:00:00Z"), Instant.parse("2026-12-22T09:00:00Z"));
        when(sessions.activeForOwner(7)).thenReturn(List.of(past, future));
        var service = new PlanningSnapshotService(profiles, blocks, tasks, sessions, plans, checkIns,
                mock(ManualSessionValidation.class),
                Clock.fixed(Instant.parse("2026-12-16T10:00:00Z"), ZoneOffset.UTC));
        var result = service.assemble(7, LocalDate.parse("2026-12-14"));
        assertEquals(1, result.snapshot().protectedAllocations().size());
        assertEquals(60, result.snapshot().tasks().get(0).reservedOtherWeeksMinutes());
        assertEquals(120, result.snapshot().tasks().get(0).remainingMinutes());
        verify(task, never()).complete(any());
        verify(profiles).findByOwnerForUpdate(7L);
        when(checkIns.findLogicalIds(7L, List.of(11L, 12L))).thenReturn(Set.of(11L, 12L));
        var checkedInResult = service.assemble(7, LocalDate.parse("2026-12-14"));
        assertEquals(true, checkedInResult.snapshot().protectedAllocations().getFirst().checkedIn());
        assertEquals(0, checkedInResult.snapshot().tasks().getFirst().reservedOtherWeeksMinutes());
    }
    private static PlanSession session(long id, long logicalId, Instant start, Instant end) {
        var session = mock(PlanSession.class);
        when(session.getId()).thenReturn(id);
        when(session.getRevisionId()).thenReturn(4L);
        when(session.getLogicalSessionId()).thenReturn(logicalId);
        when(session.getTaskId()).thenReturn(10L);
        when(session.getStartAt()).thenReturn(start);
        when(session.getEndAt()).thenReturn(end);
        return session;
    }
}
