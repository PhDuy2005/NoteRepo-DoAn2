package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.function;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.snapshot;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class MultiAgentCriticFailureTest {
    @Test
    void verifiedCandidateRemainsAvailableAfterCriticHttpFailure(@TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var supervisors = new AtomicInteger();
        var critics = new AtomicInteger();
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                String system = request.path("messages").get(0).path("content").asString();
                if (system.startsWith("Report one structured")) {
                    critics.incrementAndGet();
                    exchange.sendResponseHeaders(500, -1);
                    return;
                }
                String name;
                String args;
                if (system.startsWith("Use snapshot")) {
                    name = "validate_plan";
                    args = allocation(540, 600);
                } else {
                    name = "delegate";
                    if (supervisors.getAndIncrement() == 0) {
                        args = "{\"jobs\":[{\"role\":\"PLANNER\"}]}";
                    } else {
                        var delegated = toolResult(request, 3);
                        var candidate = SingleAgentTools.JSON.readTree(delegated.path("results").get(0).asString());
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of("jobs", List.of(
                                Map.of("role", "CRITIC", REF, candidate.path(REF).asString()))));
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
        var trace = new TraceRecorder(false, directory.toString(), Duration.ofDays(1));
        var provider = new PlanningProvider("openai", "http://127.0.0.1:"
                + server.getAddress().getPort() + "/v1", MODEL, "fixture-secret");
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT,
                    now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            assertThat(strategy.execute(snapshot(1, 91237, 540), context)).isNull();
            assertThat(critics.get()).isPositive();
            var candidates = (List<?>) ReflectionTestUtils.invokeMethod(context, "candidates");
            assertThat(candidates).hasSize(1);
            assertThat((String) ReflectionTestUtils.invokeMethod(context, "stopReason"))
                    .isEqualTo("DELEGATION_FAILED");
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }
}
