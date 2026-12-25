package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.availability.domain.entity.ManualOverrideAudit;
import com.uit.se.doan2.edumate.availability.repository.BusyBlockRepository;
import com.uit.se.doan2.edumate.availability.repository.ManualOverrideAuditRepository;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;

class E30OverrideNegativeTest {
  @Test
  void rejectsSelfReferenceAndIncompleteDirectAuditSeparately() {
    var audits = mock(ManualOverrideAuditRepository.class);
    var resolver = new ManualSessionValidation(
        mock(BusyBlockRepository.class), audits, mock(PlanSessionRepository.class), new ObjectMapper());
    var row = mock(PlanSession.class);
    when(row.getId()).thenReturn(41L);
    when(row.getOwnerId()).thenReturn(1L);
    when(row.getPlanId()).thenReturn(2L);
    when(row.getRevisionId()).thenReturn(3L);
    when(row.getLogicalSessionId()).thenReturn(4L);
    when(row.getTaskId()).thenReturn(5L);
    when(row.getStartAt()).thenReturn(Instant.parse("2026-12-25T10:00:00Z"));
    when(row.getEndAt()).thenReturn(Instant.parse("2026-12-25T11:00:00Z"));
    String incomplete = "{\"conflicts\":[{\"blockId\":9,"
        + "\"startAt\":\"2026-12-25T10:00:00Z\",\"endAt\":\"2026-12-25T11:00:00Z\"}]}";
    var audit = ManualOverrideAudit.forSession(1, 41, incomplete, Instant.parse("2026-12-25T09:00:00Z"));
    when(audits.findByOwnerIdAndAllocationId(1, 41)).thenReturn(Optional.of(audit));
    when(row.getOverrideOriginAllocationId()).thenReturn(41L);
    assertThatThrownBy(() -> resolver.copyOrigin(1, row))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("Copy has direct audit");
    when(row.getOverrideOriginAllocationId()).thenReturn(null);
    assertThatThrownBy(() -> resolver.copyOrigin(1, row))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("Invalid override audit");
  }
}
