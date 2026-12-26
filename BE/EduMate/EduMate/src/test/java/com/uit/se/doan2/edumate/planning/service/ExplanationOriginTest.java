package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;

class ExplanationOriginTest {
  @Test
  void inheritsOnlyVerifiedGenerateRevisionAndRejectsDifferentExecution() {
    var revisions = mock(PlanRevisionRepository.class);
    var sessions = mock(PlanSessionRepository.class);
    var service = new ExplanationOrigin(revisions, sessions, new ObjectMapper());
    var time = Instant.parse("2026-12-25T10:00:00Z");
    var original =
        new PlanSession(1, 2, 3, 4, 5, time, time.plusSeconds(1800), false, "AI", "{}", null, time);
    var copy =
        new PlanSession(1, 2, 6, 4, 5, time, time.plusSeconds(1800), true, "AI", "{}", null, time);
    var revision = mock(PlanRevision.class);
    when(revision.getSource()).thenReturn("GENERATE");
    when(revision.getBaseActiveRevisionId()).thenReturn(null);
    when(revisions.findByOwnerIdAndPlanIdAndId(1L, 2L, 3L)).thenReturn(Optional.of(revision));
    when(sessions.findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(1, 2, 3, 4))
        .thenReturn(Optional.of(original));
    assertThat(service.copy(original)).isEqualTo(3L);
    copy.inheritExplanationOrigin(3L);
    assertThat(service.copy(copy)).isEqualTo(3L);
    var wrong =
        new PlanSession(
            1,
            2,
            7,
            4,
            5,
            time.plusSeconds(60),
            time.plusSeconds(1860),
            false,
            "AI",
            "{}",
            null,
            time);
    wrong.inheritExplanationOrigin(3L);
    assertThatThrownBy(() -> service.copy(wrong)).isInstanceOf(IllegalStateException.class);
  }
}
