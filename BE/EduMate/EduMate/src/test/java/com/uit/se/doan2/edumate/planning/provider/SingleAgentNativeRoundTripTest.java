package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.BASELINE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.CAPACITY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.DEMAND;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.EMPTY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.function;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.submitFrom;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class SingleAgentNativeRoundTripTest {
    private static final String MESSAGES = "messages";
    private static final String ROLE = "role";
    private static final String TOOL_CALLS = "tool_calls";

    @Test
    void sdkPairsCallsWithResultsAndSubmitsAfterRepair(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var traceContext = trace.start(new TraceVersions("fixture", null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("a", DEMAND, EMPTY),
                turn("b", CAPACITY, EMPTY),
                turn("c", VALIDATE, allocation(510, 570)),
                turn("d", VALIDATE, allocation(540, 600)),
                submitFrom("e", 9)))) {
            var result = endpoint.execute(trace, traceContext, 3, AgentPolicy.current());
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(result.allocations()).singleElement().satisfies(row -> {
                assertThat(row.taskId()).isEqualTo(91237);
                assertThat(row.start().getHour()).isEqualTo(9);
            });
            assertThat(endpoint.requests()).hasSize(5);
            var first = endpoint.requests().getFirst();
            assertThat(first.path("tools").size()).isEqualTo(5);
            assertThat(first.path("tool_choice").asString()).isEqualTo("auto");
            assertThat(first.path("parallel_tool_calls").asBoolean()).isFalse();
            assertThat(first.path(MESSAGES).get(0).path(ROLE).asString()).isEqualTo("system");
            assertThat(first.path(MESSAGES).get(0).path("content").asString())
                    .contains("For each turn call exactly one provided tool")
                    .contains("Always respond with a native tool call, never a text-only message.");
            assertThat(first.path(MESSAGES).get(1).path(ROLE).asString()).isEqualTo("user");
            var second = endpoint.requests().get(1);
            var history = second.path(MESSAGES);
            assertThat(history.get(2).path(ROLE).asString()).isEqualTo("assistant");
            assertThat(history.get(2).path(TOOL_CALLS).get(0).path("id").asString()).isEqualTo("a");
            assertThat(history.get(3).path("tool_call_id").asString()).isEqualTo("a");
            assertThat(toolResult(second, 3).path("tasks").get(0).path("task").asString()).isEqualTo("t1");
            var fourth = endpoint.requests().get(3);
            assertThat(toolResult(fourth, 7).path("violations").toString()).contains("CUTOFF");
            assertThat(endpoint.requests().toString())
                    .doesNotContain("91237", "fixture-secret", "untrusted-provider-note");
        }
        var lines = Files.readAllLines(directory.resolve(traceContext.id() + ".jsonl"));
        assertThat(lines.stream().filter(line -> line.contains("\"type\":\"tool_call\""))).hasSize(5);
        assertThat(lines.stream().filter(line -> line.contains("\"type\":\"model_call\""))).hasSize(5);
        assertThat(lines.toString()).contains("\"tokens_in\":8", "\"tokens_out\":3", "SUBMITTED")
                .doesNotContain("91237", "fixture-secret", "untrusted-provider-note", "candidateRef");
    }

    @Test
    void modelCanReadBaselineWithoutCapacityAndSubmitItsFirstValidCandidate() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("a", BASELINE, EMPTY), turn("b", VALIDATE, allocation(540, 600)),
                turn("c", VALIDATE, allocation(600, 660)), submitFrom("d", 5)))) {
            var result = endpoint.execute(null, null, 3, AgentPolicy.current());
            assertThat(result).isNotNull();
            assertThat(result.allocations()).singleElement().satisfies(row ->
                    assertThat(row.start().getHour()).isEqualTo(9));
            var baseline = toolResult(endpoint.requests().get(1), 3);
            assertThat(baseline.path("totals").get(0).path("minutes").asInt()).isEqualTo(60);
            assertThat(baseline.has("candidateRef")).isFalse();
        }
    }

    @Test
    void rejectsWholeBatchEvenWhenSdkWouldDropTheUnknownVariant() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(request -> completion(TOOL_CALLS,
                List.of(function("a", VALIDATE, allocation(540, 600)),
                        Map.of("id", "b", "type", "unknown")))))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
    }

    @Test
    void reusedIdRejectsCallBeforeDispatch() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("same", DEMAND, EMPTY), turn("same", VALIDATE, allocation(540, 600))))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(2);
        }
    }

    @Test
    void rejectsTruncatedAssistantCall() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(request ->
                completion("length", List.of(function("a", VALIDATE, allocation(540, 600))))))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
    }

    @Test
    void replanSnapshotPreservesProtectedRows() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("a", VALIDATE, allocation(540, 600)), submitFrom("b", 3)))) {
            var snapshot = SingleAgentHttpFixture.replanSnapshot();
            var result = endpoint.execute(null, null, 3, AgentPolicy.current(), snapshot);
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(result.allocations()).containsAll(snapshot.protectedAllocations());
        }
    }
}
