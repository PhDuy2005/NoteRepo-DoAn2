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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanningRun;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.MultiAgentPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

class PlanningRunAcceptPolicyTest {
    private static final String FIXTURE_KEY = "simulated-test-key";
    private static final String PROVIDER = "openai";
    private static final String ROUTE = "https://example.invalid/v1";
    private static final String MODEL = "model-a";
    private static final String CHANGED = "changed";
    private static final Instant ACCEPTED = Instant.parse("2026-12-14T00:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);

    @Test
    void unavailableMultiAgentStillReplaysExistingRunButRejectsNewRun() {
        var runs = mock(PlanningRunRepository.class);
        var profiles = mock(StudentProfileRepository.class);
        var profile = mock(StudentProfile.class);
        var provider = mock(PlanningProvider.class);
        var week = LocalDate.of(2026, 12, 14);
        var prior = mock(PlanningRun.class);
        when(profiles.findByOwnerForUpdate(1L)).thenReturn(Optional.of(profile));
        when(runs.findByOwnerIdAndIdempotencyKey(1L, "old")).thenReturn(Optional.of(prior));
        when(prior.getWeekStart()).thenReturn(week);
        when(prior.getMode()).thenReturn("GENERATE");
        when(prior.getId()).thenReturn(4L);
        when(prior.getStatus()).thenReturn("SUCCEEDED");
        when(profile.getTimezone()).thenReturn("UTC");
        when(runs.lockActiveRunIds(ACCEPTED)).thenReturn(List.of());
        var snapshots = mock(PlanningSnapshotService.class);
        when(snapshots.hasEligibleTasks(org.mockito.ArgumentMatchers.anyLong(), any())).thenReturn(true);
        var service = new PlanningRunService(runs, profiles, snapshots,
                Clock.fixed(ACCEPTED, ZoneOffset.UTC), provider,
                PlanningStrategyType.MULTI_AGENT);
        assertThat(service.create(1L, week, "old").runId()).isEqualTo(4L);
        assertThatThrownBy(() -> service.create(1L, week.plusWeeks(1), "old"))
                .isInstanceOfSatisfying(AppException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("IDEMPOTENCY_CONFLICT"));
        org.mockito.Mockito.verifyNoInteractions(snapshots);
        assertThatThrownBy(() -> service.create(1L, week, "new"))
                .isInstanceOfSatisfying(AppException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("POLICY_UNAVAILABLE"));
        verify(runs, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = PlanningStrategyType.class, names = {"SINGLE_AGENT", "MULTI_AGENT"})
    void nativeStrategyQueuesAndReplaysWithinOwner(PlanningStrategyType strategy) {
        var runs = mock(PlanningRunRepository.class);
        var profiles = mock(StudentProfileRepository.class);
        var profile = mock(StudentProfile.class);
        var provider = new PlanningProvider(PROVIDER, ROUTE, MODEL, FIXTURE_KEY);
        var snapshots = mock(PlanningSnapshotService.class);
        when(snapshots.hasEligibleTasks(org.mockito.ArgumentMatchers.anyLong(), any())).thenReturn(true);
        var service = new PlanningRunService(runs, profiles, snapshots,
                Clock.fixed(ACCEPTED, ZoneOffset.UTC), provider,
                strategy);
        when(profile.getTimezone()).thenReturn("UTC");
        when(profiles.findByOwnerForUpdate(1L)).thenReturn(Optional.of(profile));
        when(profiles.findByOwnerForUpdate(2L)).thenReturn(Optional.of(profile));
        when(runs.lockActiveRunIds(ACCEPTED)).thenReturn(List.of());
        var ids = new java.util.concurrent.atomic.AtomicLong();
        when(runs.saveAndFlush(any())).thenAnswer(invocation -> {
            var run = invocation.getArgument(0, PlanningRun.class);
            ReflectionTestUtils.setField(run, "id", ids.incrementAndGet());
            when(runs.findByOwnerIdAndIdempotencyKey(run.getOwnerId(), FIXTURE_KEY)).thenReturn(Optional.of(run));
            return run;
        });

        var first = service.create(1L, WEEK, FIXTURE_KEY);
        assertThat(service.create(1L, WEEK, FIXTURE_KEY)).isEqualTo(first);
        assertThat(service.create(2L, WEEK, FIXTURE_KEY).runId()).isNotEqualTo(first.runId());
        var queued = ArgumentCaptor.forClass(PlanningRun.class);
        verify(runs, org.mockito.Mockito.times(2)).saveAndFlush(queued.capture());
        assertThat(queued.getAllValues()).allSatisfy(run -> {
            assertThat(run.getPolicy().strategy()).isEqualTo(strategy);
            assertThat(run.getPolicy().agentPolicy()).isNotNull();
            if (strategy == PlanningStrategyType.MULTI_AGENT) {
                assertThat(run.getPolicy().multiAgentPolicy()).isNotNull();
            }
            assertThat(run.getPolicy().computeDeadline()).isEqualTo(ACCEPTED.plusSeconds(55));
            assertThat(run.getDeadlineAt()).isEqualTo(ACCEPTED.plusSeconds(60));
            assertThat(provider.policyAvailable(run.getPolicy())).isTrue();
        });
    }

    @ParameterizedTest
    @EnumSource(value = PlanningStrategyType.class, names = {"SINGLE_AGENT", "MULTI_AGENT", "WORKFLOW"})
    void acceptedPolicyDetectsProviderModelAndRouteChanges(PlanningStrategyType strategy) {
        var now = Instant.parse("2026-12-14T00:00:00Z");
        var original = new PlanningProvider(PROVIDER, ROUTE, MODEL, FIXTURE_KEY);
        var policy = original.currentPolicy(strategy, now,
                now.plusSeconds(55), now.plusSeconds(60));
        assertThat(original.policyAvailable(policy)).isTrue();
        assertThat(new PlanningProvider("ollama", ROUTE, MODEL, FIXTURE_KEY)
                .policyAvailable(policy)).isFalse();
        assertThat(new PlanningProvider(PROVIDER, ROUTE, "model-b", FIXTURE_KEY)
                .policyAvailable(policy)).isFalse();
        assertThat(new PlanningProvider(PROVIDER, "https://other.invalid/v1", MODEL, FIXTURE_KEY)
                .policyAvailable(policy)).isFalse();
        assertThat(policy.toString()).doesNotContain(FIXTURE_KEY, "https://example.invalid");
        var changed = new PlanningProvider(PROVIDER, ROUTE, "model-b", "secret-b")
                .currentPolicy(strategy, now, now.plusSeconds(55), now.plusSeconds(60));
        assertThat(policy.model()).isEqualTo(MODEL);
        assertThat(changed.model()).isEqualTo("model-b");
    }

    @ParameterizedTest
    @ValueSource(strings = {"promptVersion", "promptHash", "rulesVersion", "repairCap", "agentPolicy"})
    void agentPolicyDriftPreventsExecution(String field) {
        var provider = new PlanningProvider(PROVIDER, ROUTE, MODEL, FIXTURE_KEY);
        var accepted = provider.currentPolicy(PlanningStrategyType.SINGLE_AGENT, ACCEPTED,
                ACCEPTED.plusSeconds(55), ACCEPTED.plusSeconds(60));
        var changed = new PlanningRunPolicy(accepted.strategy(), accepted.acceptedAt(), accepted.computeDeadline(),
                accepted.executionDeadline(), "repairCap".equals(field) ? 0 : accepted.repairCap(),
                accepted.provider(), accepted.model(), accepted.routeIdentity(),
                "promptVersion".equals(field) ? "changed" : accepted.promptVersion(),
                "promptHash".equals(field) ? "changed" : accepted.promptHash(),
                "rulesVersion".equals(field) ? "changed" : accepted.rulesVersion(),
                "agentPolicy".equals(field) ? null : accepted.agentPolicy());
        assertThat(provider.policyAvailable(accepted)).isTrue();
        assertThat(provider.policyAvailable(changed)).isFalse();
    }

    @Test
    void multiAgentPilotDriftAndMissingPolicyAreUnavailable() {
        var provider = new PlanningProvider(PROVIDER, ROUTE, MODEL, FIXTURE_KEY);
        var accepted = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, ACCEPTED,
                ACCEPTED.plusSeconds(55), ACCEPTED.plusSeconds(60));
        assertThat(provider.policyAvailable(accepted)).isTrue();
        var missing = new PlanningRunPolicy(accepted.strategy(), accepted.acceptedAt(), accepted.computeDeadline(),
                accepted.executionDeadline(), accepted.repairCap(), accepted.provider(), accepted.model(),
                accepted.routeIdentity(), accepted.promptVersion(), accepted.promptHash(), accepted.rulesVersion(),
                accepted.agentPolicy(), null);
        assertThat(provider.policyAvailable(missing)).isFalse();
        ReflectionTestUtils.setField(provider, "multiAppSlots", 65);
        var invalid = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, ACCEPTED,
                ACCEPTED.plusSeconds(55), ACCEPTED.plusSeconds(60));
        assertThat(provider.policyAvailable(invalid)).isFalse();
        assertThat(provider.policyAvailable(accepted)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"promptVersion", "promptHash", "rulesVersion", "budget", "policyVersion"})
    void multiAgentFrozenPromptRulesAndBudgetDriftAreUnavailable(String field) {
        var provider = new PlanningProvider(PROVIDER, ROUTE, MODEL, FIXTURE_KEY);
        var accepted = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, ACCEPTED,
                ACCEPTED.plusSeconds(55), ACCEPTED.plusSeconds(60));
        var pilot = accepted.multiAgentPolicy();
        assertThat(pilot).isEqualTo(new MultiAgentPolicy("w6.4-pilot-v3", 20, 20, 6, 8, 6, 1, 4, 2, 2));
        var changedPilot = new MultiAgentPolicy("policyVersion".equals(field) ? "w6.4-pilot-v2" : pilot.version(),
                "budget".equals(field) ? pilot.maxModelCalls() + 1 : pilot.maxModelCalls(),
                pilot.maxToolCalls(), pilot.maxDelegations(), pilot.maxSupervisorTurns(),
                pilot.maxPlannerTurns(), pilot.maxCriticTurns(), pilot.maxPlannerDelegations(),
                pilot.maxCriticDelegations(), pilot.appSlots());
        var changed = new PlanningRunPolicy(accepted.strategy(), accepted.acceptedAt(), accepted.computeDeadline(),
                accepted.executionDeadline(), accepted.repairCap(), accepted.provider(), accepted.model(),
                accepted.routeIdentity(), "promptVersion".equals(field) ? CHANGED : accepted.promptVersion(),
                "promptHash".equals(field) ? CHANGED : accepted.promptHash(),
                "rulesVersion".equals(field) ? CHANGED : accepted.rulesVersion(),
                accepted.agentPolicy(), changedPilot);

        assertThat(provider.policyAvailable(accepted)).isTrue();
        assertThat(provider.policyAvailable(changed)).isFalse();
    }
}
