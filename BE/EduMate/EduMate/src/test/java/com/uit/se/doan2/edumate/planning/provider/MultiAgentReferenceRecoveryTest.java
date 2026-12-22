package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.SUBMIT;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class MultiAgentReferenceRecoveryTest {
    private static final String DELEGATE = "delegate";
    private static final String CRITIQUE_REF = "critiqueRef";
    private static final String INVALID_CODE = "INVALID_ARGUMENTS";
    private static final String ROLE = "role";
    private static final String CRITIC = "CRITIC";
    private static final String PLANNER = "PLANNER";

    @Test
    void supervisorReceivesStateAwareHintsAndCanStillCritiqueRepairAndSubmit(@TempDir Path directory)
            throws Exception {
        var ref = new AtomicReference<String>();
        try (var fixture = new SingleAgentHttpFixture(List.of(
                request -> {
                    var schema = request.path("tools").get(0).path("function").path("parameters")
                            .path("properties").path("jobs").path("items").path("properties");
                    for (String field : List.of(REF, "attemptRef", CRITIQUE_REF)) {
                        assertThat(schema.path(field).path("description").asString()).contains("opaque");
                    }
                    return turn("before-candidate", DELEGATE, jobs(Map.of(ROLE, CRITIC))).apply(request);
                },
                request -> {
                    assertHint(lastReply(request), "UNKNOWN_CANDIDATE_REF",
                            "Delegate exactly one PLANNER job without references.");
                    return turn("initial", DELEGATE, jobs(Map.of(ROLE, PLANNER))).apply(request);
                },
                turn("initial-proposal", VALIDATE, allocation(540, 600)),
                request -> {
                    ref.set(childReply(request).path(REF).asString());
                    return turn("fake-submit", SUBMIT, json(Map.of(REF, "c_invented"))).apply(request);
                },
                request -> {
                    assertHint(lastReply(request), "UNKNOWN_CANDIDATE_REF", "Copy a verified candidateRef");
                    return turn("fake-attempt", DELEGATE,
                            jobs(Map.of(ROLE, PLANNER, "attemptRef", "a_invented"))).apply(request);
                },
                request -> {
                    assertHint(lastReply(request), "UNKNOWN_ATTEMPT_REF", "copy an attemptRef");
                    return turn("fake-critique", DELEGATE,
                            jobs(Map.of(ROLE, PLANNER, REF, ref.get(), CRITIQUE_REF, "q_invented"))).apply(request);
                },
                request -> {
                    assertHint(lastReply(request), "UNKNOWN_CRITIQUE_REF", "copy the critiqueRef");
                    return turn("critique-job", DELEGATE, jobs(Map.of(ROLE, CRITIC, REF, ref.get()))).apply(request);
                },
                request -> turn("critique", "report_critique",
                        json(Map.of(REF, ref.get(), "observation", "BALANCE"))).apply(request),
                request -> turn("repair-job", DELEGATE, jobs(Map.of(ROLE, PLANNER, REF, ref.get(),
                        CRITIQUE_REF, childReply(request).path(CRITIQUE_REF).asString()))).apply(request),
                turn("repair", VALIDATE, allocation(600, 660)),
                request -> turn("submit", SUBMIT, json(Map.of(REF, childReply(request).path(REF).asString())))
                        .apply(request)))) {
            var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
            var result = fixture.executeMultiAgent(trace, trace.start(new TraceVersions("fixture", null, MODEL)));
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(fixture.requests()).hasSize(11);
        }
    }

    private static void assertHint(JsonNode reply, String reason, String hint) {
        assertThat(reply.path("code").asString()).isEqualTo(INVALID_CODE);
        assertThat(reply.path("reason").asString()).isEqualTo(reason);
        assertThat(reply.path("hint").asString()).contains(hint).doesNotContain("invented");
    }

    private static JsonNode lastReply(JsonNode request) {
        return toolResult(request, request.path("messages").size() - 1);
    }

    private static JsonNode childReply(JsonNode request) {
        return SingleAgentTools.JSON.readTree(lastReply(request).path("results").get(0).asString());
    }

    private static String jobs(Map<String, String> job) {
        return json(Map.of("jobs", List.of(job)));
    }

    private static String json(Map<String, ?> data) {
        return SingleAgentTools.JSON.writeValueAsString(data);
    }
}
