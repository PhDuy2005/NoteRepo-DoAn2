package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class PlanningWorkerDeadlineTest {
    private static final Instant BASE_TIME = Instant.parse("2026-12-14T00:00:00Z");
    @Test
    void expiredComputeWindowFallsBackWithoutStartingWorkflow() {
        var now = Instant.parse("2026-12-14T00:00:55Z");
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        var fixture = fixture(now.minusSeconds(55), now, now.plusSeconds(5), PlanningStrategyType.WORKFLOW);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(fixture.claim())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        when(provider.fallback(any(), isNull())).thenAnswer(call -> PlanningEngine.generate(call.getArgument(0)));
        when(strategy.type()).thenReturn(PlanningStrategyType.WORKFLOW);
        when(strategy.fallbackOnFailure()).thenReturn(true);
        var worker = new PlanningWorker(tx, provider, clock, List.of(strategy, new DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            verify(strategy, never()).execute(any(), any());
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), any(), isNull(), terminal.capture());
            assertEquals("FALLBACK", terminal.getValue().outcome());
            assertEquals(PlanningStrategyType.DETERMINISTIC, terminal.getValue().actualStrategy());
            assertEquals("RULE_BASED", terminal.getValue().provenance());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void workflowSuccessRetainsAiProvenanceAndModel() {
        var now = BASE_TIME;
        var fixture = fixture(now, now.plusSeconds(55), now.plusSeconds(60), PlanningStrategyType.WORKFLOW);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(any())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        when(provider.generateWorkflow(any(), any(), isNull(), any()))
                .thenReturn(PlanningEngine.generate(fixture.capture().inputs().snapshot()));
        var strategy = new com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy(provider);
        var worker = new PlanningWorker(tx, provider, Clock.fixed(now, ZoneOffset.UTC), List.of(strategy),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            var proposal = ArgumentCaptor.forClass(PlanningProvider.Result.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), proposal.capture(), isNull(),
                    terminal.capture());
            assertEquals("AI", terminal.getValue().provenance());
            assertEquals(PlanningStrategyType.WORKFLOW, terminal.getValue().actualStrategy());
            assertEquals("model", proposal.getValue().model());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void expiredComputeWindowDoesNotStartDeterministicGeneration() {
        var now = Instant.parse("2026-12-14T00:00:55Z");
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        var fixture = fixture(now.minusSeconds(55), now, now.plusSeconds(5), PlanningStrategyType.DETERMINISTIC);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(any())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        var worker = new PlanningWorker(tx, provider, Clock.fixed(now, ZoneOffset.UTC), List.of(strategy),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            verify(strategy, never()).execute(any(), any());
            verify(tx).fail(eq(fixture.claim()), eq("COMPUTE_DEADLINE_EXCEEDED"), isNull(), any());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void deterministicAt54SecondsPublishesWithNoModelCalls() {
        var accepted = BASE_TIME;
        var fixture = fixture(accepted, accepted.plusSeconds(55), accepted.plusSeconds(60),
                PlanningStrategyType.DETERMINISTIC);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(any())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        var worker = new PlanningWorker(tx, provider, Clock.fixed(accepted.plusSeconds(54), ZoneOffset.UTC),
                List.of(new DeterministicPlanningStrategy()), mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), any(), isNull(), terminal.capture());
            assertEquals("SUCCESS", terminal.getValue().outcome());
            assertEquals(PlanningStrategyType.DETERMINISTIC, terminal.getValue().actualStrategy());
            assertEquals(0, terminal.getValue().modelCalls());
            verify(provider, never()).fallback(any(), any());
            verify(provider, never()).generateWorkflow(any(), any(), any(), any());
        } finally {
            worker.shutdown();
        }
    }

    @ParameterizedTest
    @EnumSource(value = PlanningStrategyType.class, names = {"DETERMINISTIC", "WORKFLOW"})
    void registeredCandidateSurvivesTimeoutAsPartial(PlanningStrategyType type) throws Exception {
        var now = Instant.now();
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        var fixture = fixture(now, now.plusMillis(400), now.plusSeconds(5), type);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(any())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn(type == PlanningStrategyType.WORKFLOW ? "AI" : "RULE_BASED");
        when(strategy.usesModel()).thenReturn(type == PlanningStrategyType.WORKFLOW);
        var interrupted = new CountDownLatch(1);
        when(strategy.execute(any(), any())).thenAnswer(inv -> {
            PlanningExecutionContext context = inv.getArgument(1);
            assertTrue(context.registerCandidate(PlanningEngine.generate(fixture.capture().inputs().snapshot())));
            try {
                new CountDownLatch(1).await(30, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                interrupted.countDown();
                Thread.currentThread().interrupt();
            }
            return null;
        });
        var worker = new PlanningWorker(tx, provider, Clock.systemUTC(), List.of(strategy), mock(TraceRecorder.class));
        try {
            worker.poll();
            assertTrue(interrupted.await(2, TimeUnit.SECONDS));
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), any(), isNull(), terminal.capture());
            assertEquals("PARTIAL", terminal.getValue().outcome());
            assertEquals(1, terminal.getValue().verifiedCandidates());
            assertEquals(type, terminal.getValue().actualStrategy());
            assertEquals(type == PlanningStrategyType.WORKFLOW ? "AI" : "RULE_BASED",
                    terminal.getValue().provenance());
            verify(provider, never()).fallback(any(), any());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void candidateAtCutoffOrAfterClosureIsRejected() {
        var now = BASE_TIME;
        var fixture = fixture(now, now.plusSeconds(55), now.plusSeconds(60), PlanningStrategyType.DETERMINISTIC);
        var candidate = PlanningEngine.generate(fixture.capture().inputs().snapshot());
        var atCutoff = new PlanningExecutionContext(now, null, Clock.fixed(now, ZoneOffset.UTC));
        assertFalse(atCutoff.registerCandidate(candidate));
        var closed = new PlanningExecutionContext(now.plusSeconds(55), null, Clock.fixed(now, ZoneOffset.UTC));
        closed.close();
        assertFalse(closed.registerCandidate(candidate));
    }

    @ParameterizedTest
    @EnumSource(value = PlanningStrategyType.class, names = {"DETERMINISTIC", "WORKFLOW"})
    void verifiedCandidateSurvivesExecutionFailure(PlanningStrategyType type) {
        var now = BASE_TIME;
        var fixture = fixture(now, now.plusSeconds(55), now.plusSeconds(60), type);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(any())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn(type == PlanningStrategyType.WORKFLOW ? "AI" : "RULE_BASED");
        when(strategy.usesModel()).thenReturn(type == PlanningStrategyType.WORKFLOW);
        when(strategy.failureReason()).thenReturn(type == PlanningStrategyType.WORKFLOW
                ? "PROVIDER_FAILED" : "PLAN_INVALID");
        when(strategy.execute(any(), any())).thenAnswer(inv -> {
            PlanningExecutionContext context = inv.getArgument(1);
            assertTrue(context.registerCandidate(PlanningEngine.generate(fixture.capture().inputs().snapshot())));
            throw new IllegalStateException("injected failure");
        });
        var worker = new PlanningWorker(tx, provider, Clock.fixed(now, ZoneOffset.UTC), List.of(strategy),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), any(), isNull(), terminal.capture());
            assertEquals("PARTIAL", terminal.getValue().outcome());
            assertEquals(type, terminal.getValue().actualStrategy());
            verify(provider, never()).fallback(any(), any());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void verifiedCandidateCannotPublishAfterExecutionDeadline() {
        var now = BASE_TIME;
        var current = new java.util.concurrent.atomic.AtomicReference<>(now);
        var clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(inv -> current.get());
        var fixture = fixture(now, now.plusSeconds(55), now.plusSeconds(60), PlanningStrategyType.DETERMINISTIC);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(any())).thenReturn(fixture.capture());
        when(provider.policyAvailable(any())).thenReturn(true);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        when(strategy.execute(any(), any())).thenAnswer(inv -> {
            PlanningExecutionContext context = inv.getArgument(1);
            assertTrue(context.registerCandidate(PlanningEngine.generate(fixture.capture().inputs().snapshot())));
            current.set(now.plusSeconds(60));
            return null;
        });
        var worker = new PlanningWorker(tx, provider, clock, List.of(strategy), mock(TraceRecorder.class));
        try {
            worker.poll();
            verify(tx, never()).publish(any(), any(), any(), any(), any());
            verify(tx).fail(eq(fixture.claim()), eq("DEADLINE_EXCEEDED"), isNull(), any());
        } finally {
            worker.shutdown();
        }
    }

    private record Fixture(PlanningWorkerTransactions.Claim claim, PlanningWorkerTransactions.Captured capture) { }

    private static Fixture fixture(Instant accepted, Instant compute, Instant execution, PlanningStrategyType type) {
        var week = LocalDate.of(2026, 12, 14);
        var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
                "v1", 180, 60, "MORNING", List.of(), List.of(), List.of());
        var policy = new PlanningRunPolicy(type, accepted, compute, execution, 3,
                "provider", "model", "route", "prompt", "hash", "v1");
        var claim = new PlanningWorkerTransactions.Claim(1, 1, week, "token", execution, policy, accepted);
        return new Fixture(claim, new PlanningWorkerTransactions.Captured(
                new PlanningSnapshotService.Result(1, null, List.of(), snapshot), null));
    }
}
