package com.uit.se.doan2.edumate.planning.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;

/** Grants work against one accepted run. Completing work never refunds a spent call. */
public final class PlanningBudgetPlanner {
    private static final String DEADLINE = "DEADLINE";
    private static final String PROPOSAL_LIMIT = "PROPOSAL_LIMIT";
    private static final int MAX_CONCURRENT_SUBAGENTS = 2;

    public record Grant(String reason, Instant deadline, int remainingModelCalls,
            int remainingToolCalls, int remainingProposals) {
        public boolean allowed() {
            return reason == null;
        }
    }

    // Used to exercise W6.4's shared-budget contract; the worker does not run this strategy.
    enum BranchRole { SUPERVISOR, PLANNER, OTHER }

    final class Delegation implements AutoCloseable {
        private boolean released;

        @Override
        public void close() {
            synchronized (PlanningBudgetPlanner.this) {
                if (!released) {
                    activeDelegations--;
                    released = true;
                }
            }
        }
    }

    private final PlanningStrategyType strategy;
    private final Instant computeDeadline;
    private final Instant executionDeadline;
    private final Clock clock;
    private final int maxModelCalls;
    private int maxToolCalls;
    private final int maxProposals;
    private final int maxDelegations;
    private boolean closed;
    private boolean deterministicStarted;
    private boolean fallbackStarted;
    private int modelCalls;
    private int toolCalls;
    private int proposals;
    private int lastToolStep;
    private int activeDelegations;
    private int delegations;
    private final Set<Integer> multiToolSteps = new HashSet<>();

    PlanningBudgetPlanner(PlanningRunPolicy policy, Clock clock) {
        this(policy, clock, policy.multiAgentPolicy() == null ? 0 : policy.multiAgentPolicy().maxModelCalls(),
                policy.multiAgentPolicy() == null ? 0 : policy.multiAgentPolicy().maxDelegations());
        if (policy.strategy() == PlanningStrategyType.MULTI_AGENT && policy.multiAgentPolicy() != null) {
            this.maxToolCalls = Math.max(0, policy.multiAgentPolicy().maxToolCalls());
        }
    }

    PlanningBudgetPlanner(PlanningRunPolicy policy, Clock clock, int multiModelLimit, int multiDelegationLimit) {
        this(policy.strategy(), policy.computeDeadline(), policy.executionDeadline(), clock, policy.repairCap(),
                policy.agentPolicy() == null ? 0 : policy.agentPolicy().maxSteps(), multiModelLimit,
                multiDelegationLimit);
    }

    PlanningBudgetPlanner(Instant computeDeadline, Clock clock, int repairCap) {
        this(PlanningStrategyType.WORKFLOW, computeDeadline, computeDeadline, clock, repairCap, 0, 0, 0);
    }

    private PlanningBudgetPlanner(PlanningStrategyType strategy, Instant computeDeadline, Instant executionDeadline,
            Clock clock, int repairCap, int agentSteps, int multiModelLimit, int multiDelegationLimit) {
        this.strategy = strategy;
        this.computeDeadline = computeDeadline;
        this.executionDeadline = executionDeadline;
        this.clock = clock;
        int availableProposals = 1 + Math.clamp(repairCap, 0, 3);
        this.maxProposals = strategy == PlanningStrategyType.DETERMINISTIC ? 0 : availableProposals;
        this.maxModelCalls = PlanningBudgetLimits.modelCalls(strategy, availableProposals, agentSteps, multiModelLimit);
        this.maxToolCalls = PlanningBudgetLimits.toolCalls(strategy, agentSteps, multiModelLimit);
        this.maxDelegations = strategy == PlanningStrategyType.MULTI_AGENT ? Math.max(0, multiDelegationLimit) : 0;
    }

    synchronized boolean computeOpen() {
        return !closed && clock.instant().isBefore(computeDeadline);
    }

    synchronized Duration remainingComputeTime() {
        Duration remaining = Duration.between(clock.instant(), computeDeadline);
        return closed || remaining.isNegative() ? Duration.ZERO : remaining;
    }

    synchronized boolean tryStartDeterministic() {
        if (strategy != PlanningStrategyType.DETERMINISTIC || !computeOpen() || deterministicStarted) {
            return false;
        }
        deterministicStarted = true;
        return true;
    }

    synchronized boolean tryStartFallback() {
        if (!closed || strategy == PlanningStrategyType.DETERMINISTIC
                || fallbackStarted || !clock.instant().isBefore(executionDeadline)) {
            return false;
        }
        fallbackStarted = true;
        return true;
    }

    synchronized boolean tryStartWorkflowAttempt(int attempt) {
        if (strategy != PlanningStrategyType.WORKFLOW || !computeOpen()
                || attempt != modelCalls + 1 || attempt > maxModelCalls) {
            return false;
        }
        modelCalls++;
        proposals++;
        return true;
    }

    synchronized int tryStartAgentStep() {
        if (strategy != PlanningStrategyType.SINGLE_AGENT || !computeOpen() || modelCalls >= maxModelCalls) {
            return 0;
        }
        modelCalls++;
        return modelCalls;
    }

    synchronized Grant tryStartAgentTool(int step, boolean proposal) {
        if (!computeOpen()) {
            return grant(DEADLINE);
        }
        if (strategy != PlanningStrategyType.SINGLE_AGENT || step != modelCalls
                || step <= lastToolStep || toolCalls >= maxToolCalls) {
            return grant("CALLBACK_LIMIT");
        }
        if (proposal && proposals >= maxProposals) {
            return grant(PROPOSAL_LIMIT);
        }
        lastToolStep = step;
        toolCalls++;
        if (proposal) {
            proposals++;
        }
        return grant(null);
    }

    synchronized Grant tryStartMultiModel(BranchRole role, boolean proposal) {
        if (!computeOpen()) {
            return grant(DEADLINE);
        }
        if (strategy != PlanningStrategyType.MULTI_AGENT || modelCalls >= maxModelCalls) {
            return grant("MODEL_LIMIT");
        }
        if (proposal && (role != BranchRole.PLANNER || proposals >= maxProposals)) {
            return grant(PROPOSAL_LIMIT);
        }
        modelCalls++;
        if (proposal) {
            proposals++;
        }
        return grant(null);
    }

    synchronized Delegation tryStartDelegation() {
        if (!computeOpen() || delegations >= maxDelegations || activeDelegations >= MAX_CONCURRENT_SUBAGENTS) {
            return null;
        }
        activeDelegations++;
        delegations++;
        return new Delegation();
    }

    synchronized Delegation tryStartPlannerDelegation() {
        if (proposals >= maxProposals) {
            return null;
        }
        Delegation grant = tryStartDelegation();
        if (grant != null) {
            proposals++;
        }
        return grant;
    }

    synchronized PlanningExecutionContext.DelegationBatch tryStartDelegationBatch(List<Boolean> planners) {
        long plannerCount = planners.stream().filter(Boolean::booleanValue).count();
        if (planners.isEmpty() || !computeOpen() || delegations + planners.size() > maxDelegations
                || activeDelegations + planners.size() > MAX_CONCURRENT_SUBAGENTS
                || proposals + plannerCount > maxProposals) {
            return PlanningDelegationDenial.batch(List.of(), computeOpen(), planners, proposals, maxProposals,
                    delegations, maxDelegations);
        }
        activeDelegations += planners.size();
        delegations += planners.size();
        proposals += (int) plannerCount;
        List<AutoCloseable> grants = new ArrayList<>();
        for (int i = 0; i < planners.size(); i++) {
            grants.add(new Delegation());
        }
        return new PlanningExecutionContext.DelegationBatch(grants, null);
    }

    synchronized void rollbackDelegationBatch(List<Boolean> planners) {
        delegations -= planners.size();
        proposals -= (int) planners.stream().filter(Boolean::booleanValue).count();
    }

    synchronized Grant tryStartMultiTool(int step) {
        if (!computeOpen()) {
            return grant(DEADLINE);
        }
        if (strategy != PlanningStrategyType.MULTI_AGENT || step <= 0 || step > modelCalls
                || toolCalls >= maxToolCalls || !multiToolSteps.add(step)) {
            return grant("CALLBACK_LIMIT");
        }
        toolCalls++;
        return grant(null);
    }

    synchronized void close() {
        closed = true;
    }

    synchronized int modelCalls() {
        return modelCalls;
    }

    synchronized int toolCalls() {
        return toolCalls;
    }

    synchronized int generationAttempts() {
        return proposals;
    }

    synchronized int delegations() {
        return delegations;
    }

    synchronized Grant denied(String reason) {
        return grant(reason);
    }

    private Grant grant(String reason) {
        return new Grant(reason, computeDeadline, maxModelCalls - modelCalls,
                maxToolCalls - toolCalls, maxProposals - proposals);
    }
}
