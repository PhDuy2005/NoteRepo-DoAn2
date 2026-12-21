package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.SUBMIT;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.snapshot;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

class MultiAgentToolIsolationTest {
    private static final String REPORT_CRITIQUE = "report_critique";
    @Test
    void previouslyAcceptedPilotPolicyCannotExecuteUnderChangedContract() {
        var provider = new PlanningProvider("openai", "https://example.invalid/v1", MODEL, "fixture-secret");
        var now = Instant.now();
        var current = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(30), now.plusSeconds(60));
        var p = current.multiAgentPolicy();
        var oldPilot = new PlanningRunPolicy.MultiAgentPolicy("w6.4-pilot-v1", p.maxModelCalls(),
                p.maxToolCalls(), p.maxDelegations(), p.maxSupervisorTurns(), p.maxPlannerTurns(),
                p.maxCriticTurns(), p.maxPlannerDelegations(), p.maxCriticDelegations(), p.appSlots());
        var accepted = new PlanningRunPolicy(current.strategy(), current.acceptedAt(), current.computeDeadline(),
                current.executionDeadline(), current.repairCap(), current.provider(), current.model(),
                current.routeIdentity(), current.promptVersion(), current.promptHash(), current.rulesVersion(),
                current.agentPolicy(), oldPilot);
        assertThat(provider.policyAvailable(current)).isTrue();
        assertThat(provider.policyAvailable(accepted)).isFalse();
    }

    @Test
    void feedbackIsBoundToVerifiedCandidateAndRunAndSummaryUsesVerifiedFacts() {
        var provider = new PlanningProvider("openai", "https://example.invalid/v1", MODEL, "fixture-secret");
        var now = Instant.now();
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(30), now.plusSeconds(60));
        var planningSnapshot = snapshot(1, 91237, 540);
        var first = new MultiAgentTools(
                planningSnapshot, new PlanningExecutionContext(policy, null, Clock.systemUTC()));
        var second = new MultiAgentTools(
                planningSnapshot, new PlanningExecutionContext(policy, null, Clock.systemUTC()));
        var validated = SingleAgentTools.JSON.readTree(
                first.dispatch(MultiAgentTools.Role.PLANNER, VALIDATE, allocation(540, 600), 1, null));
        String ref = validated.path(REF).asString();
        var summary = validated.path("summary");
        var candidate = first.lookup(ref);
        assertThat(summary.path("allocatedMinutes").asInt()).isEqualTo(60);
        assertThat(summary.path("allocationCount").asInt()).isEqualTo(candidate.allocations().size());
        assertThat(summary.path("priorityMinutes").get(0).asInt()).isEqualTo(60);
        assertThat(summary.path("warningCodes").toString()).isEqualTo(SingleAgentTools.JSON.writeValueAsString(
                candidate.warnings().stream().map(com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Finding::code)
                        .distinct().sorted().toList()));
        var critique = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, ref, "observation", "BALANCE"));
        var reply = SingleAgentTools.JSON.readTree(
                first.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, ref));
        String critiqueRef = reply.path("critiqueRef").asString();
        assertThat(first.critiqueContext(critiqueRef, ref)).containsEntry("observation", "BALANCE");
        assertThat(first.critiqueContext(critiqueRef, "c_other")).isNull();
        assertThat(first.critiqueContext("q_unknown", ref)).isNull();
        assertThat(second.critiqueContext(critiqueRef, ref)).isNull();
    }

    @Test
    void rolesRejectCrossRunRefsWrongTargetsExtraArgumentsAndUnauthorizedTools() {
        var provider = new PlanningProvider("openai", "https://example.invalid/v1", MODEL, "fixture-secret");
        var now = Instant.now();
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(30), now.plusSeconds(60));
        var planningSnapshot = snapshot(1, 91237, 540);
        var first = new MultiAgentTools(
                planningSnapshot, new PlanningExecutionContext(policy, null, Clock.systemUTC()));
        var second = new MultiAgentTools(
                planningSnapshot, new PlanningExecutionContext(policy, null, Clock.systemUTC()));
        var valid = SingleAgentTools.JSON.readTree(
                first.dispatch(MultiAgentTools.Role.PLANNER, VALIDATE, allocation(540, 600), 1, null));
        String ref = valid.path(REF).asString();
        assertThat(ref).startsWith("c_");

        String critique = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, ref, "observation", "BALANCE"));
        assertThat(code(first.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, ref)))
                .isEqualTo("OK");
        assertThat(code(second.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, ref)))
                .isEqualTo("UNKNOWN_CANDIDATE");
        assertThat(code(first.dispatch(
                MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, "c_wrong")))
                .isEqualTo("UNKNOWN_CANDIDATE");

        var extra = SingleAgentTools.JSON.writeValueAsString(
                Map.of(REF, ref, "observation", "BALANCE", "extra", "forbidden"));
        assertThat(code(first.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, extra, 1, ref)))
                .isEqualTo("INVALID_ARGUMENTS");
        assertThat(code(first.dispatch(
                MultiAgentTools.Role.CRITIC, VALIDATE, allocation(540, 600), 1, ref)))
                .isEqualTo("TOOL_NOT_ALLOWED");
        assertThat(code(first.dispatch(MultiAgentTools.Role.PLANNER, SUBMIT, "{}", 1, ref)))
                .isEqualTo("TOOL_NOT_ALLOWED");
        assertThat(code(first.dispatch(MultiAgentTools.Role.PLANNER, VALIDATE,
                "{\"allocations\":[],\"extra\":1}", 2, null)))
                .isEqualTo("INVALID_ARGUMENTS");
    }

    private static String code(String json) {
        return SingleAgentTools.JSON.readTree(json).path("code").asString();
    }
}
