package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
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

class OverrideOriginTest {
  @Test
  void directAuditOnAiIsCanonicalAndMissingExplicitAuditFails() {
    var audits = mock(ManualOverrideAuditRepository.class);
    var sessions = mock(PlanSessionRepository.class);
    var resolver =
        new ManualSessionValidation(
            mock(BusyBlockRepository.class), audits, sessions, new ObjectMapper());
    var row = mock(PlanSession.class);
    when(row.getId()).thenReturn(41L);
    when(row.getOverrideOriginAllocationId()).thenReturn(null);
    when(row.getOwnerId()).thenReturn(1L);
    when(row.getPlanId()).thenReturn(2L);
    when(row.getRevisionId()).thenReturn(3L);
    when(row.getLogicalSessionId()).thenReturn(4L);
    when(row.getTaskId()).thenReturn(5L);
    when(row.getStartAt()).thenReturn(Instant.parse("2026-12-25T10:00:00Z"));
    when(row.getEndAt()).thenReturn(Instant.parse("2026-12-25T11:00:00Z"));
    String details =
        "{\"operation\":\"EDIT\",\"revisionId\":3,\"confirmationFingerprint\":\""
            + "a".repeat(64)
            + "\",\"conflicts\":[{\"blockId\":9,\"startAt\":\"2026-12-25T10:00:00Z\","
            + "\"endAt\":\"2026-12-25T11:00:00Z\"}]}";
    when(audits.findByOwnerIdAndAllocationId(1, 41))
        .thenReturn(
            Optional.of(
                ManualOverrideAudit.forSession(
                    1, 41, details, Instant.parse("2026-12-25T09:00:00Z"))));
    assertThat(resolver.copyOrigin(1, row)).isEqualTo(41);
    when(row.getOverrideOriginAllocationId()).thenReturn(42L);
    when(audits.findByOwnerIdAndAllocationId(1, 41)).thenReturn(Optional.empty());
    when(audits.findByOwnerIdAndAllocationId(1, 42)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> resolver.copyOrigin(1, row)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void twoCopiesRetainOneVerifiedDirectOriginAndRejectForgedTuple() {
    var audits = mock(ManualOverrideAuditRepository.class);
    var sessions = mock(PlanSessionRepository.class);
    var resolver =
        new ManualSessionValidation(
            mock(BusyBlockRepository.class), audits, sessions, new ObjectMapper());
    var origin = row(41, null, 5);
    var first = row(52, 41L, 5);
    var second = row(63, 41L, 5);
    String details =
        "{\"operation\":\"EDIT\",\"revisionId\":3,\"confirmationFingerprint\":\""
            + "a".repeat(64)
            + "\",\"conflicts\":[{\"blockId\":9,\"startAt\":\"2026-12-25T10:00:00Z\","
            + "\"endAt\":\"2026-12-25T11:00:00Z\"}]}";
    when(audits.findByOwnerIdAndAllocationId(1, 41))
        .thenReturn(
            Optional.of(
                ManualOverrideAudit.forSession(
                    1, 41, details, Instant.parse("2026-12-25T09:00:00Z"))));
    when(sessions.findByOwnerIdAndId(1, 41)).thenReturn(Optional.of(origin));
    assertThat(resolver.copyOrigin(1, origin)).isEqualTo(41L);
    assertThat(resolver.copyOrigin(1, first)).isEqualTo(41L);
    assertThat(resolver.copyOrigin(1, second)).isEqualTo(41L);
    var forged = row(64, 41L, 6);
    assertThatThrownBy(() -> resolver.copyOrigin(1, forged))
        .isInstanceOf(IllegalStateException.class);
    when(audits.findByOwnerIdAndAllocationId(1, 52))
        .thenReturn(
            Optional.of(
                ManualOverrideAudit.forSession(
                    1, 52, details, Instant.parse("2026-12-25T09:00:00Z"))));
    assertThatThrownBy(() -> resolver.copyOrigin(1, first))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void rejectsInvalidAuditFingerprintOperationRevisionAndConflictEvidence() {
    var audits = mock(ManualOverrideAuditRepository.class);
    var resolver = new ManualSessionValidation(
        mock(BusyBlockRepository.class), audits, mock(PlanSessionRepository.class), new ObjectMapper());
    var origin = row(41, null, 5);
    String valid = "{\"operation\":\"EDIT\",\"revisionId\":3,\"confirmationFingerprint\":\""
        + "a".repeat(64) + "\",\"conflicts\":[{\"blockId\":9,"
        + "\"startAt\":\"2026-12-25T10:00:00Z\",\"endAt\":\"2026-12-25T11:00:00Z\"}]}";
    String conflict = "{\"blockId\":9,\"startAt\":\"2026-12-25T10:00:00Z\","
        + "\"endAt\":\"2026-12-25T11:00:00Z\"}";
    for (String invalid : java.util.List.of(
        valid.replace(conflict, conflict + "," + conflict),
        valid.replace(conflict, conflict + "," + conflict.replace("\"blockId\":9", "\"blockId\":8")),
        valid.replace("EDIT", "REMOVE"), valid.replace("revisionId\":3", "revisionId\":4"),
        valid.replace("a".repeat(64), "bad-fingerprint"), valid.replace("\"blockId\":9", "\"blockId\":0"),
        valid.replace("2026-12-25T10:00:00Z", "2026-12-25T12:00:00Z"))) {
      when(audits.findByOwnerIdAndAllocationId(1, 41)).thenReturn(Optional.of(
          ManualOverrideAudit.forSession(1, 41, invalid, Instant.parse("2026-12-25T09:00:00Z"))));
      assertThatThrownBy(() -> resolver.copyOrigin(1, origin)).isInstanceOf(IllegalStateException.class);
    }
  }

  private static PlanSession row(long id, Long origin, long task) {
    var row = mock(PlanSession.class);
    when(row.getId()).thenReturn(id);
    when(row.getOverrideOriginAllocationId()).thenReturn(origin);
    when(row.getOwnerId()).thenReturn(1L);
    when(row.getPlanId()).thenReturn(2L);
    when(row.getRevisionId()).thenReturn(3L);
    when(row.getLogicalSessionId()).thenReturn(4L);
    when(row.getTaskId()).thenReturn(task);
    when(row.getStartAt()).thenReturn(Instant.parse("2026-12-25T10:00:00Z"));
    when(row.getEndAt()).thenReturn(Instant.parse("2026-12-25T11:00:00Z"));
    return row;
  }
}
