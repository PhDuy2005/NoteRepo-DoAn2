package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

class PlanningRunAcceptPolicyTest {
    private static final String FIXTURE_KEY = "simulated-test-key";

    @Test
    void unsupportedStrategyStillReplaysExistingRunButRejectsNewRun() {
        var runs = mock(PlanningRunRepository.class);
        var profiles = mock(StudentProfileRepository.class);
        var profile = mock(StudentProfile.class);
        var provider = mock(PlanningProvider.class);
        var week = LocalDate.of(2026, 12, 14);
        var prior = mock(PlanningRun.class);
        when(profiles.findByOwnerForUpdate(1L)).thenReturn(Optional.of(profile));
        when(runs.findByOwnerIdAndIdempotencyKey(1L, "old")).thenReturn(Optional.of(prior));
        when(prior.getWeekStart()).thenReturn(week);
        when(prior.getId()).thenReturn(4L);
        when(prior.getStatus()).thenReturn("SUCCEEDED");
        var service = new PlanningRunService(runs, profiles, Clock.systemUTC(), provider,
                PlanningStrategyType.SINGLE_AGENT);
        assertThat(service.create(1L, week, "old").runId()).isEqualTo(4L);
        assertThatThrownBy(() -> service.create(1L, week, "new")).isInstanceOf(AppException.class);
        verify(runs, never()).saveAndFlush(any());
    }
    @Test
    void acceptedPolicyDetectsProviderModelAndRouteChanges() {
        var now = Instant.parse("2026-12-14T00:00:00Z");
        var original = new PlanningProvider("openai", "https://example.invalid/v1", "model-a", FIXTURE_KEY);
        var policy = original.currentPolicy(PlanningStrategyType.WORKFLOW, now,
                now.plusSeconds(55), now.plusSeconds(60));
        assertThat(original.policyAvailable(policy)).isTrue();
        assertThat(new PlanningProvider("ollama", "https://example.invalid/v1", "model-a", FIXTURE_KEY)
                .policyAvailable(policy)).isFalse();
        assertThat(new PlanningProvider("openai", "https://example.invalid/v1", "model-b", FIXTURE_KEY)
                .policyAvailable(policy)).isFalse();
        assertThat(new PlanningProvider("openai", "https://other.invalid/v1", "model-a", FIXTURE_KEY)
                .policyAvailable(policy)).isFalse();
        assertThat(policy.toString()).doesNotContain(FIXTURE_KEY, "https://example.invalid");
        var changed = new PlanningProvider("openai", "https://example.invalid/v1", "model-b", "secret-b")
                .currentPolicy(PlanningStrategyType.WORKFLOW, now, now.plusSeconds(55), now.plusSeconds(60));
        assertThat(policy.model()).isEqualTo("model-a");
        assertThat(changed.model()).isEqualTo("model-b");
    }
}
