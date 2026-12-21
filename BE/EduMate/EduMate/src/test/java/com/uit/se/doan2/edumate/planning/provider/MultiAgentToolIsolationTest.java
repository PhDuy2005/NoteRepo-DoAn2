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

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

class MultiAgentToolIsolationTest {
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
        assertThat(code(first.dispatch(MultiAgentTools.Role.CRITIC, "report_critique", critique, 1, ref)))
                .isEqualTo("OK");
        assertThat(code(second.dispatch(MultiAgentTools.Role.CRITIC, "report_critique", critique, 1, ref)))
                .isEqualTo("UNKNOWN_CANDIDATE");
        assertThat(code(first.dispatch(
                MultiAgentTools.Role.CRITIC, "report_critique", critique, 1, "c_wrong")))
                .isEqualTo("UNKNOWN_CANDIDATE");

        var extra = SingleAgentTools.JSON.writeValueAsString(
                Map.of(REF, ref, "observation", "BALANCE", "extra", "forbidden"));
        assertThat(code(first.dispatch(MultiAgentTools.Role.CRITIC, "report_critique", extra, 1, ref)))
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
