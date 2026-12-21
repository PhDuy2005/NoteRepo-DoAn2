package com.uit.se.doan2.edumate.planning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;

class MultiAgentProposalCeilingTest {
    @Test
    void fourPlannerReservationsShareInitialAndThreeRepairs() throws Exception {
        var now = Instant.parse("2026-01-01T00:00:00Z");
        var multi = new PlanningRunPolicy.MultiAgentPolicy("test", 20, 20, 6, 8, 3, 1, 4, 2, 2);
        var policy = new PlanningRunPolicy(PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(55),
                now.plusSeconds(60), 3, null, null, null, null, null, PlanningEngine.RULES_VERSION,
                PlanningRunPolicy.AgentPolicy.current(), multi);
        var context = new PlanningExecutionContext(policy, null, Clock.fixed(now, ZoneOffset.UTC));
        for (int i = 0; i < 4; i++) {
            var grant = context.tryStartMultiDelegationBatch(List.of(true));
            assertEquals(1, grant.size());
            grant.get(0).close();
        }
        var denied = context.reserveMultiDelegationBatch(List.of(true));
        assertTrue(denied.grants().isEmpty());
        assertEquals("PROPOSAL_LIMIT", denied.denial());
        assertEquals(4, context.generationAttempts());
        assertEquals(3, context.repairs());
        assertEquals(4, context.delegations());
    }

    @Test
    void denialReportsConcurrentSlotsAndDelegationLimit() throws Exception {
        var now = Instant.parse("2026-01-01T00:00:00Z");
        var multi = new PlanningRunPolicy.MultiAgentPolicy("test", 20, 20, 3, 8, 3, 1, 4, 2, 2);
        var policy = new PlanningRunPolicy(PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(55),
                now.plusSeconds(60), 3, null, null, null, null, null, PlanningEngine.RULES_VERSION,
                PlanningRunPolicy.AgentPolicy.current(), multi);
        var context = new PlanningExecutionContext(policy, null, Clock.fixed(now, ZoneOffset.UTC));
        var first = context.reserveMultiDelegationBatch(List.of(false));
        assertEquals("BUSY", context.reserveMultiDelegationBatch(List.of(false, false)).denial());
        first.grants().get(0).close();
        var second = context.reserveMultiDelegationBatch(List.of(false));
        second.grants().get(0).close();
        var third = context.reserveMultiDelegationBatch(List.of(false));
        third.grants().get(0).close();
        assertEquals("DELEGATION_LIMIT", context.reserveMultiDelegationBatch(List.of(false)).denial());
    }
}
