package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.DEMAND;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.EMPTY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.snapshot;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.submitFrom;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class SingleAgentEmptyRetryTest {
    private static final String FIXTURE = "fixture";
    private static final String TRACE_SUFFIX = ".jsonl";
    private static final String RETRY_EVENT = "\"type\":\"agent_retry\"";
    private static final String STOP = "stop";
    private static final String ROLE = "role";
    private static final String ASSISTANT = "assistant";
    private static final String CONTENT = "content";

    private static Map<String, ?> empty() {
        return completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, ""));
    }

    @Test
    void retriesEmptyAfterToolAndCanSubmit(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("read", DEMAND, EMPTY), request -> empty(),
                turn("validate", VALIDATE, allocation(540, 600)), submitFrom("submit", 6)))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNotNull();
            assertThat(endpoint.requests()).hasSize(4);
            var messages = endpoint.requests().get(2).path("messages");
            assertThat(messages.get(2).path("tool_calls").get(0).path("id").asString()).isEqualTo("read");
            assertThat(messages.get(3).path("tool_call_id").asString()).isEqualTo("read");
            assertThat(messages.get(4).path(ROLE).asString()).isEqualTo("user");
            assertThat(messages.get(4).path(CONTENT).asString()).containsIgnoringCase("tool");
        }
        String events = Files.readString(directory.resolve(run.id() + TRACE_SUFFIX));
        assertThat(events).contains(RETRY_EVENT, "EMPTY_NATIVE_RESPONSE", "SUBMITTED");
    }

    @Test
    void secondConsecutiveEmptyStops(@TempDir Path directory) throws Exception {
        assertSecondEmptyStops(directory, false);
    }

    @Test
    void secondNonconsecutiveEmptyStops(@TempDir Path directory) throws Exception {
        assertSecondEmptyStops(directory, true);
    }

    private void assertSecondEmptyStops(Path directory, boolean separated) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        List<Function<JsonNode, Map<String, ?>>> script = separated
                ? List.of(SingleAgentEmptyRetryTest::emptyTurn, turn("read", DEMAND, EMPTY),
                        SingleAgentEmptyRetryTest::emptyTurn)
                : List.of(SingleAgentEmptyRetryTest::emptyTurn, SingleAgentEmptyRetryTest::emptyTurn);
        try (var endpoint = new SingleAgentHttpFixture(script)) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(separated ? 3 : 2);
        }
        String events = Files.readString(directory.resolve(run.id() + TRACE_SUFFIX));
        assertThat(events.split(RETRY_EVENT, -1)).hasSize(2);
        assertThat(events).contains("\"termination\":\"PROTOCOL_ERROR\"");
    }

    private static Map<String, ?> emptyTurn(tools.jackson.databind.JsonNode request) {
        return empty();
    }

    @ParameterizedTest
    @MethodSource("emptyVariants")
    void retriesEmptyContentVariants(Map<String, ?> response) throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                request -> response, request -> completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, "stop"))))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(2);
        }
    }

    private static Stream<Map<String, ?>> emptyVariants() {
        var nullFields = new HashMap<String, Object>();
        nullFields.put(ROLE, ASSISTANT);
        nullFields.put(CONTENT, null);
        nullFields.put("tool_calls", null);
        return Stream.of(completion(STOP, Map.of(ROLE, ASSISTANT)), completion(STOP, nullFields),
                completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, "", "tool_calls", List.of())));
    }

    @Test
    void retryCannotExceedStepBudget(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        var p = AgentPolicy.current();
        var limited = new AgentPolicy(p.version(), 1, p.maxOutputTokens(), p.maxToolBytes(), p.maxHistoryBytes(),
                p.maxResponseBytes(), p.maxAllocations(), p.maxCandidates(), p.repeatThreshold(), p.cycleRepetitions());
        try (var endpoint = new SingleAgentHttpFixture(List.of(request -> empty()))) {
            assertThat(endpoint.execute(trace, run, 3, limited)).isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"STEP_LIMIT\"")
                .doesNotContain(RETRY_EVENT);
    }

    @Test
    void retryCannotExceedComputeDeadline(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        var expired = new AtomicBoolean();
        var realClock = Clock.systemUTC();
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return realClock.getZone();
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return realClock.withZone(zone);
            }

            @Override
            public Instant instant() {
                var now = realClock.instant();
                return expired.get() ? now.plusSeconds(30) : now;
            }
        };
        try (var endpoint = new SingleAgentHttpFixture(List.of(request -> {
            expired.set(true);
            return empty();
        }))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current(), snapshot(1, 91237, 540), clock))
                    .isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"COMPUTE_DEADLINE\"")
                .doesNotContain(RETRY_EVENT);
    }

    @ParameterizedTest
    @MethodSource("nonEmptyOrMalformed")
    void doesNotRetryOtherResponses(Map<String, ?> response, @TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(request -> response))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
        String events = Files.readString(directory.resolve(run.id() + TRACE_SUFFIX));
        assertThat(events).doesNotContain(RETRY_EVENT)
                .contains("\"termination\":\"PROTOCOL_ERROR\"");
    }

    private static Stream<Map<String, ?>> nonEmptyOrMalformed() {
        var errorEnvelope = new HashMap<String, Object>(empty());
        errorEnvelope.put("error", Map.of("message", "provider error"));
        return Stream.of(
                errorEnvelope,
                completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, "cannot comply")),
                completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, "", "refusal", "no")),
                completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, "", "tool_calls", "bad")),
                completion("length", Map.of(ROLE, ASSISTANT, CONTENT, "")),
                completion(STOP, Map.of(ROLE, ASSISTANT, CONTENT, "", "function_call", Map.of())));
    }
}
