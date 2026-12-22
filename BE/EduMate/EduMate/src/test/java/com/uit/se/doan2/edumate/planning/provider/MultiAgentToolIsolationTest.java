package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.SUBMIT;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.snapshot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

class MultiAgentToolIsolationTest {
    private static final String OBSERVATION = "observation";
    private static final String BALANCE = "BALANCE";
    private static final String ROLE = "role";
    private static final String REPORT_CRITIQUE = "report_critique";

    @Test
    void supervisorReferencesAreRunLocalAndBoundToTheirRoles() {
        var provider = new PlanningProvider("openai", "https://example.invalid/v1", MODEL, "fixture-secret");
        var now = Instant.now();
        var policy = provider.currentPolicy(
                PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(30), now.plusSeconds(60));
        var planningSnapshot = snapshot(1, 91237, 540);
        var first = new MultiAgentTools(
                planningSnapshot, new PlanningExecutionContext(policy, null, Clock.systemUTC()));
        var second = new MultiAgentTools(
                planningSnapshot, new PlanningExecutionContext(policy, null, Clock.systemUTC()));
        String candidate = SingleAgentTools.JSON.readTree(first.dispatch(
                MultiAgentTools.Role.PLANNER, VALIDATE, allocation(540, 600), 1, null)).path(REF).asString();
        String attempt = SingleAgentTools.JSON.readTree(first.dispatch(
                MultiAgentTools.Role.PLANNER, VALIDATE, "{\"allocations\":[]}", 2, null))
                .path("attemptRef").asString();
        String critique = SingleAgentTools.JSON.readTree(first.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE,
                SingleAgentTools.JSON.writeValueAsString(Map.of(REF, candidate, OBSERVATION, BALANCE)),
                1, candidate)).path("critiqueRef").asString();
        assertThat(candidate).startsWith("c_");
        assertThat(attempt).startsWith("a_");
        assertThat(critique).startsWith("q_");
        var plannerRepair = Map.of(ROLE, "PLANNER", "attemptRef", attempt);
        var criticJob = Map.of(ROLE, "CRITIC", REF, candidate);
        var parallelPlanner = Map.of(ROLE, "PLANNER", REF, candidate);
        var feedbackRepair = Map.of(ROLE, "PLANNER", REF, candidate, "critiqueRef", critique);
        assertThat(MultiAgentDelegationParser.parse(jobs(plannerRepair), first, policy.multiAgentPolicy(), 0, 0))
                .singleElement().satisfies(job -> assertThat(job.ref()).isEqualTo(attempt));
        assertThat(MultiAgentDelegationParser.parse(jobs(feedbackRepair), first, policy.multiAgentPolicy(), 0, 0))
                .singleElement().satisfies(job -> assertThat(job.critiqueRef()).isEqualTo(critique));
        var parallel = SingleAgentTools.JSON.valueToTree(Map.of("jobs", List.of(parallelPlanner, criticJob)));
        assertThat(MultiAgentDelegationParser.parse(parallel, first, policy.multiAgentPolicy(), 0, 0)).hasSize(2);
        assertThatThrownBy(() -> MultiAgentDelegationParser.parse(
                jobs(criticJob), second, policy.multiAgentPolicy(), 0, 0))
                .isInstanceOf(MultiAgentDelegationParser.InvalidReference.class);
        assertThatThrownBy(() -> MultiAgentDelegationParser.parse(
                jobs(plannerRepair), second, policy.multiAgentPolicy(), 0, 0))
                .isInstanceOf(MultiAgentDelegationParser.InvalidReference.class);
        String otherCandidate = SingleAgentTools.JSON.readTree(second.dispatch(
                MultiAgentTools.Role.PLANNER, VALIDATE, allocation(540, 600), 1, null)).path(REF).asString();
        assertThat(otherCandidate).startsWith("c_").isNotEqualTo(candidate);
        assertThatThrownBy(() -> MultiAgentDelegationParser.parse(
                jobs(Map.of(ROLE, "PLANNER", REF, otherCandidate, "critiqueRef", critique)),
                second, policy.multiAgentPolicy(), 0, 0))
                .isInstanceOf(MultiAgentDelegationParser.InvalidReference.class);
    }

    private static tools.jackson.databind.JsonNode jobs(Map<String, String> job) {
        return SingleAgentTools.JSON.valueToTree(Map.of("jobs", List.of(job)));
    }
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
        var critique = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, ref, OBSERVATION, BALANCE));
        var reply = SingleAgentTools.JSON.readTree(
                first.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, ref));
        String critiqueRef = reply.path("critiqueRef").asString();
        assertThat(first.critiqueContext(critiqueRef, ref)).containsEntry(OBSERVATION, BALANCE);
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

        String critique = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, ref, OBSERVATION, BALANCE));
        assertThat(code(first.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, ref)))
                .isEqualTo("OK");
        assertThat(code(second.dispatch(MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, ref)))
                .isEqualTo("UNKNOWN_CANDIDATE");
        assertThat(code(first.dispatch(
                MultiAgentTools.Role.CRITIC, REPORT_CRITIQUE, critique, 1, "c_wrong")))
                .isEqualTo("UNKNOWN_CANDIDATE");

        var extra = SingleAgentTools.JSON.writeValueAsString(
                Map.of(REF, ref, OBSERVATION, BALANCE, "extra", "forbidden"));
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
