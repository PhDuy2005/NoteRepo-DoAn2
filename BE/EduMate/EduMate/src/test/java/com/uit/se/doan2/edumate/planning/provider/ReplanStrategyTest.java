package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

class ReplanStrategyTest {
    @Test
    void deterministicAndWorkflowPreserveProtectedAllocation() {
        var snapshot = SingleAgentHttpFixture.replanSnapshot();
        var provider = new PlanningProvider((role, input, deadline) ->
                "{\"allocations\":[{\"task\":\"t1\",\"start\":540,\"end\":600}]}");
        for (var strategy : java.util.List.of(new DeterministicPlanningStrategy(),
                new WorkflowPlanningStrategy(provider))) {
            var now = Instant.now();
            var policy = provider.currentPolicy(strategy.type(), now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            var result = strategy.execute(snapshot, context);
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(result.allocations()).containsAll(snapshot.protectedAllocations());
        }
    }
}
