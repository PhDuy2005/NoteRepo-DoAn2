package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.function;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class MultiAgentSequentialTest {
    @Test
    void supervisorRunsPlannerCriticPlannerInOrderWithIsolatedHistories(@TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var supervisor = new AtomicInteger();
        var planner = new AtomicInteger();
        var ref = new AtomicReference<String>();
        var selected = new AtomicReference<String>();
        var histories = new ArrayList<String>();
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                var messages = request.path("messages");
                String system = messages.get(0).path("content").asString();
                String name;
                String args;
                if (system.startsWith("Delegate planning")) {
                    int turn = supervisor.getAndIncrement();
                    if (turn == 0) {
                        name = "delegate";
                        args = "{\"jobs\":[{\"role\":\"PLANNER\"}]}";
                    } else if (turn == 1) {
                        var toolReply = toolResult(request, 3).path("results").get(0).asString();
                        var result = SingleAgentTools.JSON.readTree(toolReply);
                        ref.set(result.path(REF).asString());
                        name = "delegate";
                        args = jobs("CRITIC", ref.get());
                    } else if (turn == 2) {
                        name = "delegate";
                        var critique = SingleAgentTools.JSON.readTree(
                                toolResult(request, 5).path("results").get(0).asString());
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of("jobs", List.of(Map.of(
                                "role", "PLANNER", REF, ref.get(),
                                "critiqueRef", critique.path("critiqueRef").asString()))));
                    } else {
                        name = "submit_plan";
                        var result = SingleAgentTools.JSON.readTree(
                                toolResult(request, 7).path("results").get(0).asString());
                        assertThat(result.path("summary").path("allocatedMinutes").asInt()).isEqualTo(60);
                        selected.set(result.path(REF).asString());
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, selected.get()));
                    }
                } else {
                    histories.add(messages.toString());
                    if (system.startsWith("Use snapshot")) {
                        name = "validate_plan";
                        args = planner.getAndIncrement() == 0 ? allocation(540, 600) : allocation(600, 660);
                    } else {
                        name = "report_critique";
                        var critique = Map.of(REF, ref.get(), "observation", "BALANCE");
                        args = SingleAgentTools.JSON.writeValueAsString(critique);
                    }
                }
                byte[] body = SingleAgentTools.JSON.writeValueAsBytes(completion("tool_calls", List.of(
                        function("call-" + java.util.UUID.randomUUID(), name, args))));
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var traceContext = trace.start(new TraceVersions("fixture", null, MODEL));
        var provider = new PlanningProvider("openai", "http://127.0.0.1:"
                + server.getAddress().getPort() + "/v1", MODEL, "fixture-secret");
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT,
                    now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
            var replanSnapshot = SingleAgentHttpFixture.replanSnapshot();
            var candidate = strategy.execute(replanSnapshot, context);
            assertThat(candidate).isNotNull();
            assertThat(candidate.valid()).isTrue();
            assertThat(candidate.allocations()).containsAll(replanSnapshot.protectedAllocations());
            assertThat(histories).hasSize(3);
            assertThat(histories.get(0)).doesNotContain(ref.get());
            assertThat(histories.get(1)).contains(ref.get()).doesNotContain("validate_plan");
            assertThat(histories.get(2)).contains(ref.get()).doesNotContain("report_critique");
            assertThat(histories.get(2)).contains("BALANCE", "observation");
            assertThat(selected.get()).startsWith("c_").isNotEqualTo(ref.get());
            var spans = Files.readAllLines(directory.resolve(traceContext.id() + ".jsonl")).stream()
                    .map(SingleAgentTools.JSON::readTree)
                    .filter(e -> "transport_span".equals(e.path("type").asString()))
                    .filter(e -> !"supervisor".equals(e.path("role").asString())).toList();
            assertThat(spans).hasSize(3);
            for (int i = 1; i < spans.size(); i++) {
                assertThat(spans.get(i - 1).path("end_ns").asLong())
                        .isLessThanOrEqualTo(spans.get(i).path("start_ns").asLong());
            }
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }

    private static String jobs(String role, String ref) {
        return SingleAgentTools.JSON.writeValueAsString(Map.of("jobs", List.of(Map.of("role", role, REF, ref))));
    }
}
