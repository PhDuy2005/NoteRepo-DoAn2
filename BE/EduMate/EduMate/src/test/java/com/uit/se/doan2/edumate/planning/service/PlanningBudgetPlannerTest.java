package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.service.PlanningBudgetPlanner.BranchRole;

class PlanningBudgetPlannerTest {
    private static final Instant ACCEPTED_AT = Instant.parse("2026-12-21T00:00:00Z");

    @ParameterizedTest
    @EnumSource(PlanningStrategyType.class)
    void allStrategiesInheritTheDeadlineFromAcceptance(PlanningStrategyType strategy) {
        var clock = new MutableClock(ACCEPTED_AT.plusSeconds(52));
        var budget = new PlanningBudgetPlanner(policy(strategy, 3), clock, 4, 2);
        assertEquals(Duration.ofSeconds(3), budget.remainingComputeTime());
        assertTrue(budget.computeOpen());
        if (strategy == PlanningStrategyType.MULTI_AGENT) {
            assertTrue(budget.tryStartMultiModel(BranchRole.SUPERVISOR, false).allowed());
        }
        clock.moveTo(ACCEPTED_AT.plusSeconds(55));
        assertEquals(Duration.ZERO, budget.remainingComputeTime());
        assertFalse(budget.computeOpen());
        assertFalse(budget.tryStartDeterministic());
        assertFalse(budget.tryStartWorkflowAttempt(1));
        assertEquals(0, budget.tryStartAgentStep());
        assertFalse(budget.tryStartMultiModel(BranchRole.PLANNER, true).allowed());
        assertNull(budget.tryStartDelegation());
    }

    @Test
    void deterministicHasOneComputationAndNoOtherGrants() {
        var budget = new PlanningBudgetPlanner(policy(PlanningStrategyType.DETERMINISTIC, 3), liveClock());
        assertTrue(budget.tryStartDeterministic());
        assertFalse(budget.tryStartDeterministic());
        assertFalse(budget.tryStartWorkflowAttempt(1));
        assertEquals(0, budget.tryStartAgentStep());
        assertFalse(budget.tryStartAgentTool(1, true).allowed());
        assertFalse(budget.tryStartMultiModel(BranchRole.PLANNER, true).allowed());
        assertNull(budget.tryStartDelegation());
        assertEquals(0, budget.modelCalls());
        assertEquals(0, budget.generationAttempts());
        assertEquals(0, budget.toolCalls());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 3})
    void workflowChargesOneProposalPerModelAndRespectsRepairCap(int repairCap) {
        var budget = new PlanningBudgetPlanner(policy(PlanningStrategyType.WORKFLOW, repairCap), liveClock());
        for (int i = 1; i <= repairCap + 1; i++) {
            assertTrue(budget.tryStartWorkflowAttempt(i));
            assertFalse(budget.tryStartWorkflowAttempt(i));
        }
        assertFalse(budget.tryStartWorkflowAttempt(repairCap + 2));
        assertFalse(budget.tryStartAgentTool(1, true).allowed());
        assertNull(budget.tryStartDelegation());
        assertEquals(repairCap + 1, budget.modelCalls());
        assertEquals(repairCap + 1, budget.generationAttempts());
        assertEquals(0, budget.toolCalls());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 3})
    void agentSeparatesStepsToolsAndProposalsIncludingOnTheTwelfthStep(int repairCap) {
        var budget = new PlanningBudgetPlanner(policy(PlanningStrategyType.SINGLE_AGENT, repairCap), liveClock());
        assertFalse(budget.tryStartAgentTool(1, true).allowed());
        for (int i = 1; i <= 12; i++) {
            assertEquals(i, budget.tryStartAgentStep());
            if (i == repairCap + 2) {
                assertEquals("PROPOSAL_LIMIT", budget.tryStartAgentTool(i, true).reason());
                continue;
            }
            assertTrue(budget.tryStartAgentTool(i, i <= repairCap + 1).allowed());
            assertFalse(budget.tryStartAgentTool(i, false).allowed());
        }
        assertEquals(0, budget.tryStartAgentStep());
        assertEquals(12, budget.modelCalls());
        assertEquals(11, budget.toolCalls());
        assertEquals(repairCap + 1, budget.generationAttempts());
        assertNull(budget.tryStartDelegation());
    }

    @Test
    void fallbackRetainsOriginalExecutionDeadlineAndGrantsOnce() {
        var clock = new MutableClock(ACCEPTED_AT.plusSeconds(59));
        var policy = policy(PlanningStrategyType.SINGLE_AGENT, 3);
        var budget = new PlanningBudgetPlanner(policy, clock);
        assertFalse(budget.tryStartFallback());
        budget.close();
        assertTrue(budget.tryStartFallback());
        assertFalse(budget.tryStartFallback());

        clock.moveTo(policy.executionDeadline());
        var reopenedAfterShutdown = new PlanningBudgetPlanner(policy, clock);
        reopenedAfterShutdown.close();
        assertFalse(reopenedAfterShutdown.tryStartFallback());
    }

    @Test
    void competingMultiAgentPlannerBranchesShareTheLastProposal() throws Exception {
        var policy = policy(PlanningStrategyType.MULTI_AGENT, 0);
        var shared = new PlanningBudgetPlanner(policy, liveClock(), 5, 2);
        var independent = new PlanningBudgetPlanner(policy, liveClock(), 5, 2);
        assertFalse(shared.tryStartMultiModel(BranchRole.SUPERVISOR, true).allowed());
        assertTrue(shared.tryStartMultiModel(BranchRole.SUPERVISOR, false).allowed());

        var ready = new CountDownLatch(2);
        var race = new CountDownLatch(1);
        Callable<Boolean> branch = () -> {
            ready.countDown();
            assertTrue(race.await(5, TimeUnit.SECONDS));
            return shared.tryStartMultiModel(BranchRole.PLANNER, true).allowed();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(branch);
            var second = executor.submit(branch);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            race.countDown();
            assertTrue(first.get(5, TimeUnit.SECONDS) ^ second.get(5, TimeUnit.SECONDS));
        }
        assertEquals(2, shared.modelCalls());
        assertEquals(1, shared.generationAttempts());
        assertEquals(0, shared.toolCalls());
        assertTrue(independent.tryStartMultiModel(BranchRole.PLANNER, true).allowed());
    }

    @Test
    void multiAgentReleasesConcurrencyOnceWithoutRefundingDelegations() {
        var budget = new PlanningBudgetPlanner(policy(PlanningStrategyType.MULTI_AGENT, 3), liveClock(), 7, 3);
        try (var first = budget.tryStartDelegation(); var second = budget.tryStartDelegation()) {
            assertNotNull(first);
            assertNotNull(second);
            assertNull(budget.tryStartDelegation());
            first.close();
            first.close();
            try (var third = budget.tryStartDelegation()) {
                assertNotNull(third);
                assertEquals(3, budget.delegations());
                assertNull(budget.tryStartDelegation());
            }
        }
        assertNull(budget.tryStartDelegation());
        budget.close();
        assertFalse(budget.tryStartMultiModel(BranchRole.PLANNER, true).allowed());
    }

    @Test
    void multiAgentToolGrantIsScopedToAStartedModelInvocation() {
        var budget = new PlanningBudgetPlanner(policy(PlanningStrategyType.MULTI_AGENT, 3), liveClock(), 4, 2);

        assertFalse(budget.tryStartMultiTool(1).allowed(), "tool callback cannot precede its model call");
        assertTrue(budget.tryStartMultiModel(BranchRole.SUPERVISOR, false).allowed());
        assertTrue(budget.tryStartMultiTool(1).allowed());
        assertFalse(budget.tryStartMultiTool(1).allowed(), "an invocation gets at most one tool grant");

        assertTrue(budget.tryStartMultiModel(BranchRole.OTHER, false).allowed());
        assertTrue(budget.tryStartMultiTool(2).allowed(), "a later invocation has its own grant");
        assertEquals(2, budget.modelCalls());
        assertEquals(2, budget.toolCalls());
    }

    @Test
    void multiAgentEnforcesSharedModelToolAndProposalCeilings() {
        var budget = new PlanningBudgetPlanner(policy(PlanningStrategyType.MULTI_AGENT, 0), liveClock(), 2, 2);

        assertTrue(budget.tryStartMultiModel(BranchRole.PLANNER, true).allowed());
        assertEquals("PROPOSAL_LIMIT", budget.tryStartMultiModel(BranchRole.PLANNER, true).reason());
        assertTrue(budget.tryStartMultiModel(BranchRole.OTHER, false).allowed());
        assertFalse(budget.tryStartMultiModel(BranchRole.SUPERVISOR, false).allowed());
        assertTrue(budget.tryStartMultiTool(1).allowed());
        assertTrue(budget.tryStartMultiTool(2).allowed());
        assertEquals("CALLBACK_LIMIT", budget.tryStartMultiTool(1).reason());
        assertEquals(2, budget.modelCalls());
        assertEquals(2, budget.toolCalls());
        assertEquals(1, budget.generationAttempts());
    }

    @Test
    void multiAgentBatchAdmissionRejectsAtomicallyAndRollbackRestoresReservations() {
        var multiPolicy = new PlanningRunPolicy.MultiAgentPolicy("test", 4, 4, 4, 4, 3, 1, 3, 1, 2);
        var runPolicy = policy(PlanningStrategyType.MULTI_AGENT, 0, multiPolicy);
        var context = new PlanningExecutionContext(runPolicy, null, liveClock());

        assertTrue(context.tryStartMultiDelegationBatch(List.of(true, true)).isEmpty(),
                "a batch that exceeds the proposal ceiling must not partially reserve a child slot");
        assertEquals(0, context.delegations());
        assertEquals(0, context.generationAttempts());

        var accepted = context.tryStartMultiDelegationBatch(List.of(true));
        assertNotNull(accepted);
        assertEquals(1, context.delegations());
        assertEquals(1, context.generationAttempts());
        context.rollbackMultiDelegationBatch(List.of(true));
        accepted.forEach(grant -> {
            try {
                grant.close();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertEquals(0, context.delegations());
        assertEquals(0, context.generationAttempts());

        var retried = context.tryStartMultiDelegationBatch(List.of(true));
        assertNotNull(retried, "rollback must return the reservations for an executor-rejected batch");
    }

    @Test
    void closedClaimRejectsLateCallbacksCandidatesAndUsage() {
        var context = new PlanningExecutionContext(policy(PlanningStrategyType.SINGLE_AGENT, 3), null, liveClock());
        var candidate = emptyResult();
        assertEquals(1, context.tryStartAgentStep());
        context.recordTokens(100, 20);
        assertTrue(context.tryStartAgentTool(1, true).allowed());
        assertTrue(context.registerCandidate(candidate));
        assertEquals(2, context.tryStartAgentStep());
        context.close();

        context.recordTokens(200, 30);
        context.recordStopReason("POSSIBLE_LOOP");
        assertFalse(context.tryStartAgentTool(2, false).allowed());
        assertFalse(context.trySubmitCandidate(candidate));
        assertFalse(context.registerCandidate(candidate));
        assertEquals(0, context.tryStartAgentStep());
        assertEquals(1, context.verifiedCandidates());
        assertEquals(2, context.modelCalls());
        assertEquals(100L, context.inputTokens());
        assertEquals(20L, context.outputTokens());
        assertFalse(context.usageAvailable());
        assertNull(context.stopReason());
    }

    @Test
    void submitRequiresARegisteredResultFromThisClaimAndClosesReasoning() {
        var policy = policy(PlanningStrategyType.SINGLE_AGENT, 3);
        var context = new PlanningExecutionContext(policy, null, liveClock());
        var otherClaim = new PlanningExecutionContext(policy, null, liveClock());
        var candidate = emptyResult();
        var external = emptyResult();
        assertEquals(candidate, external);
        assertTrue(context.registerCandidate(candidate));
        assertTrue(otherClaim.registerCandidate(external));
        assertFalse(context.trySubmitCandidate(external));
        assertTrue(context.trySubmitCandidate(candidate));
        assertFalse(context.trySubmitCandidate(candidate));
        assertEquals(0, context.tryStartAgentStep());
        assertFalse(context.tryStartAgentTool(1, false).allowed());
        assertFalse(context.registerCandidate(external));
    }

    private static PlanningEngine.Result emptyResult() {
        return new PlanningEngine.Result(PlanningEngine.RULES_VERSION, List.of(), List.of(), List.of());
    }

    private static PlanningRunPolicy policy(PlanningStrategyType strategy, int repairCap) {
        return policy(strategy, repairCap, null);
    }

    private static PlanningRunPolicy policy(PlanningStrategyType strategy, int repairCap,
            PlanningRunPolicy.MultiAgentPolicy multiPolicy) {
        return new PlanningRunPolicy(strategy, ACCEPTED_AT, ACCEPTED_AT.plusSeconds(55), ACCEPTED_AT.plusSeconds(60),
                repairCap, null, null, null, null, null, PlanningEngine.RULES_VERSION,
                strategy == PlanningStrategyType.SINGLE_AGENT ? AgentPolicy.current() : null, multiPolicy);
    }

    private static Clock liveClock() {
        return Clock.fixed(ACCEPTED_AT, ZoneOffset.UTC);
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        private MutableClock(Instant initial) {
            this.now = new AtomicReference<>(initial);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }

        void moveTo(Instant time) {
            now.set(time);
        }
    }
}
