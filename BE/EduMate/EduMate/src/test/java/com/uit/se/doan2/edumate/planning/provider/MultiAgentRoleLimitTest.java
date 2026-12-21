package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.allocation;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.function;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.snapshot;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.toolResult;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class MultiAgentRoleLimitTest {
    @ParameterizedTest
    @CsvSource({"false,PROPOSAL_LIMIT", "true,DELEGATION_LIMIT"})
    void deniedRoleLimitReportsActualBudgetAndRemainsRecoverable(boolean critics, String reason,
            @TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var supervisor = new AtomicInteger();
        var children = new AtomicInteger();
        var reference = new AtomicReference<String>();
        var denied = new AtomicReference<String>();
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                String system = request.path("messages").get(0).path("content").asString();
                String name;
                String args;
                if (system.startsWith("Delegate planning")) {
                    int turn = supervisor.getAndIncrement();
                    if (turn == 1) {
                        var first = toolResult(request, 3).path("results").get(0).asString();
                        reference.set(SingleAgentTools.JSON.readTree(first).path("candidateRef").asString());
                    }
                    int limit = critics ? 6 : 4;
                    if (turn > limit) {
                        denied.set(toolResult(request, 3 + limit * 2).path("code").asString());
                        name = "submit_plan";
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of("candidateRef", reference.get()));
                    } else {
                        name = "delegate";
                        boolean critic = critics && turn >= 4;
                        var job = critic ? Map.of("role", "CRITIC", "candidateRef", reference.get())
                                : Map.of("role", "PLANNER");
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of("jobs", List.of(job)));
                    }
                } else {
                    children.incrementAndGet();
                    boolean planner = system.startsWith("Use snapshot");
                    name = planner ? "validate_plan" : "report_critique";
                    args = planner ? allocation(540, 600) : SingleAgentTools.JSON.writeValueAsString(
                            Map.of("candidateRef", reference.get(), "observation", "NONE"));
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
                    now, now.plusSeconds(25), now.plusSeconds(30));
            var context = new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
            assertThat(strategy.execute(snapshot(1, 91237, 540), context)).isNotNull();
            assertThat(children.get()).isEqualTo(critics ? 6 : 4);
            assertThat(denied.get()).isEqualTo("BUDGET_DENIED");
            assertThat(Files.readString(directory.resolve(traceContext.id() + ".jsonl")))
                    .contains("\"error\":\"" + reason + "\"");
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }
}
