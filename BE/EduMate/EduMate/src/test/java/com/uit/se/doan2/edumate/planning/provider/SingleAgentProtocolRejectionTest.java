package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.DEMAND;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.EMPTY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.SUBMIT;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.function;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.snapshot;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.submitFrom;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class SingleAgentProtocolRejectionTest {
    private static final String FINISH = "tool_calls";
    private static final String CALL_TYPE = "function";
    private static final String FORMAT_VALID = allocation(540, 600);

    @ParameterizedTest(name = "{0}")
    @MethodSource("rejectedResponses")
    void rejectsResponseWithoutDispatch(String name, Map<String, ?> response, @TempDir Path directory)
            throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions("fixture", null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(request -> response))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).as(name).isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
        String recorded = Files.readString(directory.resolve(run.id() + ".jsonl"));
        assertThat(recorded).contains("\"type\":\"tool_rejected\"", "\"termination\":\"PROTOCOL_ERROR\"")
                .doesNotContain("\"type\":\"tool_call\"");
    }

    private static Stream<Arguments> rejectedResponses() {
        var text = SingleAgentTools.JSON.writeValueAsString(function("fake", VALIDATE, FORMAT_VALID));
        return Stream.of(
                Arguments.of("text tool spoof", completion("stop", Map.of("role", "assistant", "content", text))),
                Arguments.of("missing call ID", completion(FINISH, List.of(
                        Map.of("type", CALL_TYPE, CALL_TYPE, Map.of("name", VALIDATE, "arguments", FORMAT_VALID))))),
                Arguments.of("blank call ID", completion(FINISH, List.of(function("", VALIDATE, FORMAT_VALID)))),
                Arguments.of("unknown tool", completion(FINISH, List.of(function("id", "apply_plan", EMPTY)))),
                Arguments.of("submit batch", completion(FINISH, List.of(function("id", VALIDATE, FORMAT_VALID),
                        function("submit", SUBMIT, EMPTY)))));
    }

    @Test
    void aGenuineReferenceFromAnotherRunCannotSubmitHere() throws Exception {
        String foreignReference;
        try (var first = new SingleAgentHttpFixture(List.of(
                turn("validate", VALIDATE, FORMAT_VALID), submitFrom("selected", 3)))) {
            assertThat(first.execute(null, null, 3, AgentPolicy.current())).isNotNull();
            foreignReference = toolResult(first.requests().getLast(), 3).path(REF).asString();
            assertThat(foreignReference).startsWith("c_");
        }
        String tryForeign = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, foreignReference));
        try (var second = new SingleAgentHttpFixture(List.of(
                turn("foreign", SUBMIT, tryForeign), turn("read", DEMAND, EMPTY),
                turn("validate", VALIDATE, FORMAT_VALID), submitFrom("selected", 7)))) {
            var result = second.execute(null, null, 3, AgentPolicy.current(), snapshot(2, 96123, 540));
            assertThat(result).isNotNull();
            assertThat(result.allocations()).singleElement().satisfies(
                    row -> assertThat(row.taskId()).isEqualTo(96123));
            var history = second.requests().getLast();
            assertThat(toolResult(history, 3).toString()).isEqualTo("{\"code\":\"UNKNOWN_CANDIDATE\"}");
            assertThat(toolResult(history, 7).path(REF).asString()).isNotEqualTo(foreignReference);
        }
    }
}
