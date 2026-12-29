package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class W11SupervisorPreparationTest {
    private static final String BEFORE_CUTOFF = SingleAgentHttpFixture.allocation(300, 360);
    private static final PlanningStrategyType TYPE = PlanningStrategyType.MULTI_AGENT;

    @Test
    void serialRepairsRejectedPlanBeforeBatch(@TempDir Path dir) throws Exception {
        var preparation = execute(dir, true, List.of(BEFORE_CUTOFF), true);
        assertThat(preparation.retryReason()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void parallelRestartsInvalidArgumentsBeforeBatch(@TempDir Path dir) throws Exception {
        var preparation = execute(dir, false, List.of("{"), true);
        assertThat(preparation.retryReason()).isEqualTo("INVALID_ARGUMENTS");
    }

    @Test
    void repeatedFailureNeverStartsBatch(@TempDir Path dir) throws Exception {
        var preparation = execute(dir, false, List.of(BEFORE_CUTOFF, "{"), false);
        assertThat(preparation.failure()).isEqualTo("INVALID_ARGUMENTS");
        assertThatThrownBy(preparation::verify).isInstanceOf(AssertionError.class)
                .hasMessageContaining("CANDIDATE_PREPARATION_FAILED");
    }

    private W11ComparativeTransport.Preparation execute(Path dir, boolean serial, List<String> inputs,
            boolean success) throws Exception {
        var trace = new TraceRecorder(true, dir.toString(), Duration.ofDays(1));
        var id = trace.start(new TraceVersions("fixture", null, SingleAgentHttpFixture.MODEL));
        var snapshot = SingleAgentHttpFixture.snapshot(11, 90231, 540);
        try (var fixture = new W11ComparativeTransport(TYPE, inputs)) {
            fixture.prepare(snapshot);
            var provider = fixture.provider(trace);
            var strategy = W11ComparativeTransport.multi(provider, trace, serial);
            try {
                var now = Instant.now();
                var policy = provider.currentPolicy(TYPE, now, now.plusSeconds(55), now.plusSeconds(60));
                var context = new PlanningExecutionContext(policy, id, Clock.systemUTC());
                var result = strategy.execute(snapshot, context);
                assertThat(fixture.preparation().retries()).isOne();
                if (success) {
                    assertThat(result).isNotNull();
                    assertThat(result.valid()).isTrue();
                    fixture.verify(8);
                } else {
                    assertThat(result).isNull();
                    var events = java.nio.file.Files.readString(dir.resolve(id.id() + ".jsonl"));
                    assertThat(events).contains("PROTOCOL_ERROR").doesNotContain("PROVIDER_FAILED", "critic");
                }
                W11Executor.checkReleased(strategy, policy.multiAgentPolicy().appSlots());
                return fixture.preparation();
            } finally {
                strategy.shutdown();
            }
        }
    }
}
