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
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class PlanningWorkerDeadlineTest {
    private static final Instant BASE_TIME = Instant.parse("2026-12-14T00:00:00Z");
    private static final String AGENT_PROVENANCE = "AI";
    private static final String PARTIAL = "PARTIAL";
    private static final String RULE_BASED = "RULE_BASED";
    @Test
    void multiAgentWithoutCandidateFallsBackToDeterministic() {
        var fixture = fixture(BASE_TIME, BASE_TIME.plusSeconds(55), BASE_TIME.plusSeconds(60),
                PlanningStrategyType.MULTI_AGENT);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(fixture.claim())).thenReturn(fixture.capture());
        when(provider.policyAvailable(fixture.claim().policy())).thenReturn(true);
        when(provider.fallback(any(), isNull())).thenAnswer(inv -> PlanningEngine.generate(inv.getArgument(0)));
        when(strategy.type()).thenReturn(PlanningStrategyType.MULTI_AGENT);
        when(strategy.fallbackOnFailure()).thenReturn(true);
        when(strategy.failureReason()).thenReturn("PROVIDER_FAILED");
        var worker = new PlanningWorker(tx, provider, Clock.fixed(BASE_TIME, ZoneOffset.UTC),
                List.of(strategy, new DeterministicPlanningStrategy()), mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), any(), isNull(), terminal.capture());
            assertEquals("FALLBACK", terminal.getValue().outcome());
            assertEquals(PlanningStrategyType.DETERMINISTIC, terminal.getValue().actualStrategy());
            assertEquals(RULE_BASED, terminal.getValue().provenance());
        } finally {
            worker.shutdown();
        }
    }
    @Test
    void unavailableMultiAgentPolicyFailsBeforeCaptureOrProviderCall() {
        var fixture = fixture(BASE_TIME, BASE_TIME.plusSeconds(55), BASE_TIME.plusSeconds(60),
                PlanningStrategyType.MULTI_AGENT);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(strategy.type()).thenReturn(PlanningStrategyType.MULTI_AGENT);
        when(provider.policyAvailable(fixture.claim().policy())).thenReturn(false);
        var worker = new PlanningWorker(tx, provider, Clock.fixed(BASE_TIME, ZoneOffset.UTC),
                List.of(strategy), mock(TraceRecorder.class));
        try {
            worker.poll();
            verify(tx).fail(eq(fixture.claim()), eq("POLICY_UNAVAILABLE"), isNull(), isNull());
            verify(tx, never()).capture(any());
            verify(strategy, never()).execute(any(), any());
        } finally {
            worker.shutdown();
        }
    }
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
            assertEquals(RULE_BASED, terminal.getValue().provenance());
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
        when(strategy.provenance()).thenReturn(type == PlanningStrategyType.WORKFLOW ? "AI" : RULE_BASED);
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
            assertEquals(PARTIAL, terminal.getValue().outcome());
            assertEquals(1, terminal.getValue().verifiedCandidates());
            assertEquals(type, terminal.getValue().actualStrategy());
            assertEquals(type == PlanningStrategyType.WORKFLOW ? "AI" : RULE_BASED,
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
        when(strategy.provenance()).thenReturn(type == PlanningStrategyType.WORKFLOW ? "AI" : RULE_BASED);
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
            assertEquals(PARTIAL, terminal.getValue().outcome());
            assertEquals(type, terminal.getValue().actualStrategy());
            verify(provider, never()).fallback(any(), any());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void verifiedCandidateCannotPublishAfterExecutionDeadline() {
        var now = BASE_TIME;
        var current = new AtomicReference<>(now);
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

    @Test
    void unavailableAgentPolicyFailsBeforeSnapshotOrModel() {
        var now = BASE_TIME;
        var fixture = fixture(now, now.plusSeconds(55), now.plusSeconds(60), PlanningStrategyType.SINGLE_AGENT);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(strategy.type()).thenReturn(PlanningStrategyType.SINGLE_AGENT);
        var worker = new PlanningWorker(tx, provider, Clock.fixed(now, ZoneOffset.UTC), List.of(strategy),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            verify(tx).fail(eq(fixture.claim()), eq("POLICY_UNAVAILABLE"), isNull(), isNull());
            verify(tx, never()).capture(any());
            verify(strategy, never()).execute(any(), any());
            verify(provider, never()).fallback(any(), any());
        } finally {
            worker.shutdown();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void singleAgentSettlesSubmittedAndRecoveredCandidatesWithDistinctCounters(boolean submit) {
        var now = BASE_TIME;
        var fixture = fixture(now, now.plusSeconds(55), now.plusSeconds(60), PlanningStrategyType.SINGLE_AGENT);
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(fixture.claim())).thenReturn(fixture.capture());
        when(provider.policyAvailable(fixture.claim().policy())).thenReturn(true);
        when(strategy.type()).thenReturn(PlanningStrategyType.SINGLE_AGENT);
        when(strategy.provenance()).thenReturn(AGENT_PROVENANCE);
        when(strategy.usesModel()).thenReturn(true);
        when(strategy.execute(any(), any())).thenAnswer(inv -> {
            PlanningExecutionContext context = inv.getArgument(1);
            assertTrue(context.tryStartAgentTool(context.tryStartAgentStep(), false).allowed());
            assertTrue(context.tryStartAgentTool(context.tryStartAgentStep(), true).allowed());
            var candidate = PlanningEngine.generate(fixture.capture().inputs().snapshot());
            assertTrue(context.registerCandidate(candidate));
            int step = context.tryStartAgentStep();
            if (submit) {
                assertTrue(context.tryStartAgentTool(step, false).allowed());
                assertTrue(context.trySubmitCandidate(candidate));
                return candidate;
            }
            context.recordStopReason("PROTOCOL_ERROR");
            // A candidate returned without submit is never an agent SUCCESS.
            return candidate;
        });
        var worker = new PlanningWorker(tx, provider, Clock.fixed(now, ZoneOffset.UTC), List.of(strategy),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), any(), isNull(), terminal.capture());
            var receipt = terminal.getValue();
            assertEquals(submit ? "SUCCESS" : PARTIAL, receipt.outcome());
            assertEquals(submit ? "COMPLETED" : "PROTOCOL_ERROR", receipt.termination());
            assertEquals(PlanningStrategyType.SINGLE_AGENT, receipt.actualStrategy());
            assertEquals(AGENT_PROVENANCE, receipt.provenance());
            assertEquals(3, receipt.modelCalls());
            assertEquals(submit ? 3 : 2, receipt.toolCalls());
            assertEquals(1, receipt.generationAttempts());
            assertEquals(0, receipt.repairs());
            assertEquals(0, receipt.delegations());
            assertFalse(receipt.usageAvailable());
        } finally {
            worker.shutdown();
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"SINGLE_AGENT,true", "SINGLE_AGENT,false",
            "MULTI_AGENT,true", "MULTI_AGENT,false"})
    void submitAtDeadlineUsesOnlyTheDecisionAcceptedBeforeCutoff(
            PlanningStrategyType type, boolean submitBeforeCutoff) {
        var cutoff = BASE_TIME.plusSeconds(55);
        var fixture = fixture(BASE_TIME, cutoff, BASE_TIME.plusSeconds(60), type,
                List.of(new TaskDemand(1, 1, LocalDate.of(2026, 12, 14).atTime(18, 0), 30, 60, 0)));
        var snapshot = fixture.capture().inputs().snapshot();
        var start = snapshot.weekStart().atTime(9, 0);
        var first = PlanningEngine.validate(snapshot,
                List.of(new Allocation(1, 1, start, start.plusHours(1), false, false)));
        var chosen = PlanningEngine.validate(snapshot,
                List.of(new Allocation(1, 1, start.plusHours(2), start.plusHours(3), false, false)));
        var current = new AtomicReference<>(BASE_TIME);
        var clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(call -> current.get());
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(fixture.claim())).thenReturn(fixture.capture());
        when(provider.policyAvailable(fixture.claim().policy())).thenReturn(true);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn(AGENT_PROVENANCE);
        when(strategy.usesModel()).thenReturn(true);
        when(strategy.execute(any(), any())).thenAnswer(inv -> {
            PlanningExecutionContext context = inv.getArgument(1);
            if (type == PlanningStrategyType.SINGLE_AGENT) {
                assertTrue(context.tryStartAgentTool(context.tryStartAgentStep(), true).allowed());
            }
            assertTrue(context.registerCandidate(first));
            if (type == PlanningStrategyType.SINGLE_AGENT) {
                assertTrue(context.tryStartAgentTool(context.tryStartAgentStep(), true).allowed());
            }
            assertTrue(context.registerCandidate(chosen));
            if (type == PlanningStrategyType.SINGLE_AGENT) {
                assertTrue(context.tryStartAgentTool(context.tryStartAgentStep(), false).allowed());
            }
            if (!submitBeforeCutoff) {
                current.set(cutoff);
            }
            assertEquals(submitBeforeCutoff, context.trySubmitCandidate(chosen));
            current.set(cutoff);
            return submitBeforeCutoff ? chosen : null;
        });
        var worker = new PlanningWorker(tx, provider, clock, List.of(strategy), mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            var proposal = ArgumentCaptor.forClass(PlanningProvider.Result.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), proposal.capture(), isNull(),
                    terminal.capture());
            assertEquals(submitBeforeCutoff ? "SUCCESS" : PARTIAL, terminal.getValue().outcome());
            assertEquals((submitBeforeCutoff ? chosen : first).allocations(), proposal.getValue().allocations());
        } finally {
            worker.shutdown();
        }
    }

    @ParameterizedTest
    @EnumSource(value = PlanningStrategyType.class, names = {"SINGLE_AGENT", "MULTI_AGENT"})
    void partialRecoveryChoosesTheHigherVerifiedPriorityVector(PlanningStrategyType type) {
        var midnight = BASE_TIME.atOffset(ZoneOffset.UTC).toLocalDateTime();
        var fixture = fixture(BASE_TIME, BASE_TIME.plusSeconds(55), BASE_TIME.plusSeconds(60),
                type, List.of(new TaskDemand(1, 1, midnight.plusMinutes(90), 30, 90, 0)));
        var snapshot = fixture.capture().inputs().snapshot();
        // Preferred 60-minute W5 session leaves a 15-minute fragment after the break.
        var lower = PlanningEngine.generate(snapshot);
        var higher = PlanningEngine.validate(snapshot,
                List.of(new Allocation(1, 1, midnight, midnight.plusMinutes(90), false, false)));
        assertTrue(lower.valid());
        assertTrue(higher.valid());
        assertTrue(PlanningEngine.comparePriority(snapshot, higher, lower) > 0);

        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(fixture.claim())).thenReturn(fixture.capture());
        when(provider.policyAvailable(fixture.claim().policy())).thenReturn(true);
        when(strategy.type()).thenReturn(type);
        when(strategy.provenance()).thenReturn(AGENT_PROVENANCE);
        when(strategy.usesModel()).thenReturn(true);
        when(strategy.execute(any(), any())).thenAnswer(invocation -> {
            PlanningExecutionContext context = invocation.getArgument(1);
            assertTrue(context.registerCandidate(lower));
            assertTrue(context.registerCandidate(higher));
            context.recordStopReason("POSSIBLE_LOOP");
            return null;
        });
        var worker = new PlanningWorker(tx, provider, Clock.fixed(BASE_TIME, ZoneOffset.UTC), List.of(strategy),
                mock(TraceRecorder.class));
        try {
            worker.poll();
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            var proposal = ArgumentCaptor.forClass(PlanningProvider.Result.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), proposal.capture(), isNull(),
                    terminal.capture());
            assertEquals(PARTIAL, terminal.getValue().outcome());
            assertEquals("POSSIBLE_LOOP", terminal.getValue().termination());
            assertEquals(2, terminal.getValue().verifiedCandidates());
            assertEquals(higher.allocations(), proposal.getValue().allocations());
            verify(provider, never()).fallback(any(), any());
        } finally {
            worker.shutdown();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void multiAgentRescuePreservesFirstFailureAndBreaksTiesByGrantOrder(boolean finishAfterCutoff) {
        var fixture = fixture(BASE_TIME, BASE_TIME.plusSeconds(55), BASE_TIME.plusSeconds(60),
                PlanningStrategyType.MULTI_AGENT, List.of(new TaskDemand(1, 1,
                        LocalDate.of(2026, 12, 14).atTime(18, 0), 30, 60, 0)));
        var snapshot = fixture.capture().inputs().snapshot();
        var start = snapshot.weekStart().atTime(9, 0);
        var firstAllocation = new Allocation(1, 1, start, start.plusHours(1), false, false);
        var secondAllocation = new Allocation(1, 1, start.plusHours(2), start.plusHours(3), false, false);
        var firstGranted = PlanningEngine.validate(snapshot, List.of(firstAllocation));
        var secondGranted = PlanningEngine.validate(snapshot, List.of(secondAllocation));
        assertTrue(firstGranted.valid());
        assertTrue(secondGranted.valid());
        assertEquals(0, PlanningEngine.comparePriority(snapshot, firstGranted, secondGranted));
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        var now = new AtomicReference<>(BASE_TIME);
        var clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(invocation -> now.get());
        when(tx.claim()).thenReturn(fixture.claim());
        when(tx.capture(fixture.claim())).thenReturn(fixture.capture());
        when(provider.policyAvailable(fixture.claim().policy())).thenReturn(true);
        when(strategy.type()).thenReturn(PlanningStrategyType.MULTI_AGENT);
        when(strategy.provenance()).thenReturn(AGENT_PROVENANCE);
        when(strategy.usesModel()).thenReturn(true);
        when(strategy.execute(any(), any())).thenAnswer(invocation -> {
            PlanningExecutionContext context = invocation.getArgument(1);
            assertTrue(context.registerCandidate(secondGranted, 2));
            assertTrue(context.registerCandidate(firstGranted, 1));
            context.recordStopReason("DELEGATION_FAILED");
            assertFalse(context.registerCandidate(firstGranted, 3));
            if (finishAfterCutoff) {
                now.set(BASE_TIME.plusSeconds(55));
            }
            return null;
        });
        var worker = new PlanningWorker(tx, provider, clock,
                List.of(strategy), mock(TraceRecorder.class));
        try {
            worker.poll();
            var proposal = ArgumentCaptor.forClass(PlanningProvider.Result.class);
            var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
            verify(tx).publish(eq(fixture.claim()), eq(fixture.capture()), proposal.capture(),
                    isNull(), terminal.capture());
            assertEquals(PARTIAL, terminal.getValue().outcome());
            assertEquals("DELEGATION_FAILED", terminal.getValue().termination());
            assertEquals(PlanningStrategyType.MULTI_AGENT, terminal.getValue().actualStrategy());
            assertEquals(AGENT_PROVENANCE, terminal.getValue().provenance());
            assertEquals(firstGranted.allocations(), proposal.getValue().allocations());
        } finally {
            worker.shutdown();
        }
    }

    @Test
    void occupiedExecutorFallsBackWithoutStartingSecondModel() throws Exception {
        var fixture = fixture(BASE_TIME, BASE_TIME.plusSeconds(55), BASE_TIME.plusSeconds(60),
                PlanningStrategyType.SINGLE_AGENT);
        var first = fixture.claim();
        var second = new PlanningWorkerTransactions.Claim(2, 2, first.week(), "other", first.deadline(),
                first.policy(), first.claimedAt());
        var tx = mock(PlanningWorkerTransactions.class);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(tx.claim()).thenReturn(first, second);
        when(tx.capture(first)).thenReturn(fixture.capture());
        when(tx.capture(second)).thenReturn(fixture.capture());
        when(provider.policyAvailable(first.policy())).thenReturn(true);
        when(provider.fallback(any(), isNull())).thenAnswer(call -> PlanningEngine.generate(call.getArgument(0)));
        when(strategy.type()).thenReturn(PlanningStrategyType.SINGLE_AGENT);
        when(strategy.fallbackOnFailure()).thenReturn(true);
        var modelStarted = new CountDownLatch(1);
        var releaseModel = new CountDownLatch(1);
        when(strategy.execute(any(), any())).thenAnswer(invocation -> {
            PlanningExecutionContext context = invocation.getArgument(1);
            assertEquals(1, context.tryStartAgentStep());
            modelStarted.countDown();
            assertTrue(releaseModel.await(10, TimeUnit.SECONDS));
            return null;
        });
        var worker = new PlanningWorker(tx, provider, Clock.fixed(BASE_TIME, ZoneOffset.UTC),
                List.of(strategy, new DeterministicPlanningStrategy()), mock(TraceRecorder.class));
        try (var callers = Executors.newVirtualThreadPerTaskExecutor()) {
            var firstPoll = callers.submit(worker::poll);
            try {
                assertTrue(modelStarted.await(5, TimeUnit.SECONDS));
                worker.poll();
                var terminal = ArgumentCaptor.forClass(PlanningRunTerminal.class);
                verify(tx).publish(eq(second), eq(fixture.capture()), any(), isNull(), terminal.capture());
                assertEquals("FALLBACK", terminal.getValue().outcome());
                assertEquals("COMPUTE_BUSY", terminal.getValue().termination());
                assertEquals(0, terminal.getValue().modelCalls());
                assertEquals(0, terminal.getValue().toolCalls());
                verify(strategy).execute(any(), any());
            } finally {
                releaseModel.countDown();
            }
            firstPoll.get(5, TimeUnit.SECONDS);
        } finally {
            worker.shutdown();
        }
    }

    private record Fixture(PlanningWorkerTransactions.Claim claim, PlanningWorkerTransactions.Captured capture) { }

    private static Fixture fixture(Instant accepted, Instant compute, Instant execution, PlanningStrategyType type) {
        return fixture(accepted, compute, execution, type, List.of());
    }

    private static Fixture fixture(Instant accepted, Instant compute, Instant execution, PlanningStrategyType type,
            List<TaskDemand> tasks) {
        var week = LocalDate.of(2026, 12, 14);
        var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
                "v1", 180, 60, "MORNING", List.of(), tasks, List.of());
        var policy = new PlanningRunPolicy(type, accepted, compute, execution, 3,
                "provider", "model", "route", "prompt", "hash", "v1",
                type == PlanningStrategyType.SINGLE_AGENT || type == PlanningStrategyType.MULTI_AGENT
                        ? AgentPolicy.current() : null);
        var claim = new PlanningWorkerTransactions.Claim(1, 1, week, "token", execution, policy, accepted);
        return new Fixture(claim, new PlanningWorkerTransactions.Captured(
                new PlanningSnapshotService.Result(1, null, List.of(), snapshot), null));
    }
}
