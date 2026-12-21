package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.SUBMIT;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class MultiAgentSlotContentionTest {
    @Test
    void sharedAppSlotRejectsOtherRunUntilActiveChildExits(@TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var plannerCalls = new AtomicInteger();
        var busyReplies = new AtomicInteger();
        try (var serverThreads = Executors.newCachedThreadPool(); var callers = Executors.newCachedThreadPool()) {
            server.setExecutor(serverThreads);
            server.createContext("/v1/chat/completions", exchange -> {
                try (exchange) {
                    var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                    var messages = request.path("messages");
                    String role = messages.get(0).path("content").asString();
                    String name;
                    String args;
                    if (role.startsWith("Use snapshot")) {
                        int ordinal = plannerCalls.incrementAndGet();
                        if (ordinal == 1) {
                            started.countDown();
                            try {
                                if (!release.await(10, TimeUnit.SECONDS)) {
                                    throw new IllegalStateException("timeout");
                                }
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                return;
                            }
                        }
                        name = VALIDATE;
                        args = allocation(540, 600);
                    } else if (messages.size() == 2) {
                        name = "delegate";
                        args = "{\"jobs\":[{\"role\":\"PLANNER\"}]}";
                    } else {
                        var reply = toolResult(request, 3);
                        if ("BUSY".equals(reply.path("code").asString())) {
                            busyReplies.incrementAndGet();
                            exchange.sendResponseHeaders(503, -1);
                            return;
                        }
                        var result = SingleAgentTools.JSON.readTree(reply.path("results").get(0).asString());
                        name = SUBMIT;
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, result.path(REF).asString()));
                    }
                    var response = completion("tool_calls", List.of(function(
                            java.util.UUID.randomUUID().toString(), name, args)));
                    byte[] bytes = SingleAgentTools.JSON.writeValueAsBytes(response);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                }
            });
            server.start();
            var provider = new PlanningProvider("openai", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                    MODEL, "fixture-secret");
            ReflectionTestUtils.setField(provider, "multiAppSlots", 1);
            var trace = new TraceRecorder(false, directory.toString(), Duration.ofDays(1));
            var strategy = new MultiAgentPlanningStrategy(provider, trace);
            try {
                var first = callers.submit(() -> execute(strategy, provider));
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(execute(strategy, provider)).isNull();
                assertThat(busyReplies.get()).isEqualTo(1);
                assertThat(plannerCalls.get()).isEqualTo(1);
                release.countDown();
                assertThat(first.get(10, TimeUnit.SECONDS)).isNotNull();
                assertThat(execute(strategy, provider)).isNotNull();
                assertThat(plannerCalls.get()).isEqualTo(2);
            } finally {
                release.countDown();
                strategy.shutdown();
                server.stop(0);
            }
        }
    }

    private static com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Result execute(
            MultiAgentPlanningStrategy strategy, PlanningProvider provider) {
        var now = Instant.now();
        var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, now,
                now.plusSeconds(20), now.plusSeconds(25));
        return strategy.execute(snapshot(1, 91237, 540), new PlanningExecutionContext(policy, null, Clock.systemUTC()));
    }
}
