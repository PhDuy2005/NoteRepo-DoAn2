package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.BASELINE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.CAPACITY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.DEMAND;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.EMPTY;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.submitFrom;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class SingleAgentLimitsTest {
    private static final String CODE = "code";
    private static final String CANDIDATE_REF = "candidateRef";
    private static final String INVALID_ARGUMENTS = "INVALID_ARGUMENTS";
    private static final String FIXTURE = "fixture";
    private static final String TRACE_SUFFIX = ".jsonl";

    @Test
    void stepTwelveMaySubmitWhenNoProposalsRemain(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        var script = throughEleven();
        script.add(submitFrom("m12", 23));
        try (var endpoint = new SingleAgentHttpFixture(script)) {
            var result = endpoint.execute(trace, run, 3, AgentPolicy.current());
            assertThat(result).isNotNull();
            assertThat(result.allocations().getFirst().start().getHour()).isEqualTo(11);
            assertThat(endpoint.requests()).hasSize(12);
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"SUBMITTED\"");
    }

    @Test
    void stopsAtTwelveWhenOnlyValidationOccurred(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        var script = throughEleven();
        script.add(turn("m12", CAPACITY, EMPTY));
        try (var endpoint = new SingleAgentHttpFixture(script)) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(12);
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"STEP_LIMIT\"");
    }

    @Test
    void repeatingReadPairStopsButSingleRepeatedReadCanProceed(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", DEMAND, EMPTY), turn("m2", CAPACITY, EMPTY),
                turn("m3", DEMAND, "{ }"), turn("m4", CAPACITY, EMPTY)))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNull();
            assertThat(endpoint.requests()).hasSize(4);
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"POSSIBLE_LOOP\"");
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", DEMAND, EMPTY), turn("m2", DEMAND, EMPTY),
                turn("m3", VALIDATE, allocation(540, 600)), submitFrom("m4", 7)))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNotNull();
        }
    }

    @Test
    void repeatingSameVerifiedAllocationIsNotProgress(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        String reordered = "{\"allocations\":[{\"end\":600, \"start\":540,\"task\":\"t1\"}]}";
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, allocation(540, 600)), turn("m2", VALIDATE, reordered),
                turn("m3", VALIDATE, allocation(540, 600))))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNull();
            var third = endpoint.requests().getLast();
            assertThat(toolResult(third, 3).path(CANDIDATE_REF).asString())
                    .isNotEqualTo(toolResult(third, 5).path(CANDIDATE_REF).asString());
            assertThat(endpoint.requests()).hasSize(3);
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"POSSIBLE_LOOP\"");
    }

    @Test
    void changedAllocationsWithTheSameVerifierErrorDoNotTriggerLoop(@TempDir Path directory) throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var run = trace.start(new TraceVersions(FIXTURE, null, MODEL));
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, allocation(510, 570)),
                turn("m2", VALIDATE, allocation(515, 575)),
                turn("m3", VALIDATE, allocation(520, 580)),
                turn("m4", VALIDATE, allocation(540, 600)), submitFrom("m5", 9)))) {
            assertThat(endpoint.execute(trace, run, 3, AgentPolicy.current())).isNotNull();
            assertThat(endpoint.requests()).hasSize(5);
            var history = endpoint.requests().getLast();
            for (int index : List.of(3, 5, 7)) {
                var reply = toolResult(history, index);
                assertThat(reply.path(CODE).asString()).isEqualTo("VALIDATION_FAILED");
                assertThat(reply.path("violations").get(0).asString()).isEqualTo("CUTOFF");
            }
        }
        assertThat(Files.readString(directory.resolve(run.id() + TRACE_SUFFIX)))
                .contains("\"termination\":\"SUBMITTED\"").doesNotContain("POSSIBLE_LOOP");
    }

    @Test
    void deniedExtraProposalDoesNotPreventSubmittingFirstCandidate() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, allocation(540, 600)),
                turn("m2", VALIDATE, allocation(600, 660)), submitFrom("m3", 3)))) {
            assertThat(endpoint.execute(null, null, 0, AgentPolicy.current())).isNotNull();
            assertThat(toolResult(endpoint.requests().getLast(), 5).path(CODE).asString())
                    .isEqualTo("PROPOSAL_LIMIT");
        }
    }

    @Test
    void strictMalformedArgumentsSpendOnlyTheAllowedProposals() throws Exception {
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, "{\"allocations\":[],\"allocations\":[]}"),
                turn("m2", VALIDATE, EMPTY + EMPTY),
                turn("m3", VALIDATE, "{\"allocations\":[],\"owner\":12}"),
                turn("m4", VALIDATE, "{\"allocations\":[{\"task\":\"t2\",\"start\":540,\"end\":600}]}"),
                turn("m5", VALIDATE, allocation(540, 600)),
                turn("m6", DEMAND, EMPTY)))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNull();
            var history = endpoint.requests().getLast();
            for (int index : List.of(3, 5, 7, 9)) {
                assertThat(toolResult(history, index).path(CODE).asString()).isEqualTo(INVALID_ARGUMENTS);
            }
            assertThat(toolResult(history, 11).path(CODE).asString()).isEqualTo("PROPOSAL_LIMIT");
        }
    }

    @Test
    void utf8BytesOverTheArgumentLimitPreventASecondRequest() throws Exception {
        var limits = new AgentPolicy(FIXTURE, 12, 4096, 64, 256 * 1024, 256 * 1024, 336, 4, 3, 2);
        String exact = "{\"x\":\"" + "é".repeat(28) + "\"}";
        assertThat(SingleAgentTools.bytes(exact)).isEqualTo(64);
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, exact), turn("m2", VALIDATE, exact + " ")))) {
            assertThat(endpoint.execute(null, null, 3, limits)).isNull();
            assertThat(endpoint.requests()).hasSize(2);
            assertThat(toolResult(endpoint.requests().getLast(), 3).path(CODE).asString())
                    .isEqualTo(INVALID_ARGUMENTS);
        }
    }

    @Test
    void hugeNumericOffsetCannotWrapIntoValidMinute() throws Exception {
        String overflow = "{\"allocations\":[{\"task\":\"t1\",\"start\":18446744073709552156,\"end\":600}]}";
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, overflow), turn("m2", VALIDATE, allocation(540, 600)),
                submitFrom("m3", 5)))) {
            assertThat(endpoint.execute(null, null, 3, AgentPolicy.current())).isNotNull();
            assertThat(toolResult(endpoint.requests().getLast(), 3).path(CODE).asString())
                    .isEqualTo(INVALID_ARGUMENTS);
        }
    }

    @Test
    void responseBytesAreCappedBeforeSdkHistory() throws Exception {
        var limits = new AgentPolicy(FIXTURE, 12, 4096, 64 * 1024, 256 * 1024, 512, 336, 4, 3, 2);
        try (var endpoint = new SingleAgentHttpFixture(List.of(
                turn("m1", VALIDATE, "{\"padding\":\"" + "x".repeat(512) + "\"}")))) {
            assertThat(endpoint.execute(null, null, 3, limits)).isNull();
            assertThat(endpoint.requests()).hasSize(1);
        }
    }

    private static List<Function<JsonNode, Map<String, ?>>> throughEleven() {
        return new ArrayList<>(List.of(
                turn("m1", DEMAND, EMPTY), turn("m2", CAPACITY, EMPTY), turn("m3", BASELINE, EMPTY),
                turn("m4", DEMAND, EMPTY), turn("m5", BASELINE, EMPTY), turn("m6", CAPACITY, EMPTY),
                turn("m7", DEMAND, EMPTY), turn("m8", VALIDATE, allocation(510, 570)),
                turn("m9", VALIDATE, allocation(540, 600)), turn("m10", VALIDATE, allocation(600, 660)),
                turn("m11", VALIDATE, allocation(660, 720))));
    }
}
