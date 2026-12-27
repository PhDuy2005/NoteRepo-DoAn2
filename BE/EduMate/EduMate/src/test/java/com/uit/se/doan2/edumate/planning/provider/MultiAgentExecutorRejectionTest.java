package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class MultiAgentExecutorRejectionTest {
    @Test
    void secondSubmissionRejectedBeforeBarrierRollsBackBothChildren(@TempDir Path directory) throws Exception {
        var provider = new PlanningProvider("openai", "http://127.0.0.1:1/v1", MODEL, "fixture-secret");
        var strategy = new MultiAgentPlanningStrategy(provider,
                new TraceRecorder(false, directory.toString(), Duration.ofDays(1)));
        var executor = (java.util.concurrent.ThreadPoolExecutor) ReflectionTestUtils.getField(strategy, "children");
        try (executor) {
            assertThat(executor).isNotNull();
            executor.setMaximumPoolSize(1);
            var now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT,
                    now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            var tools = new MultiAgentTools(snapshot(1, 91237, 540), context);
            var jobs = List.of(new MultiAgentPlanningStrategy.Job(MultiAgentTools.Role.PLANNER, null, 1),
                    new MultiAgentPlanningStrategy.Job(MultiAgentTools.Role.CRITIC, null, 1));
            String reply = ReflectionTestUtils.invokeMethod(strategy, "delegate", jobs, tools, context, "parent");
            assertThat(reply).contains("BUSY");
            assertThat((Integer) ReflectionTestUtils.invokeMethod(context, "delegations")).isZero();
            assertThat((Integer) ReflectionTestUtils.invokeMethod(context, "modelCalls")).isZero();
            var slots = (java.util.concurrent.Semaphore) ReflectionTestUtils.getField(strategy, "slots");
            assertThat(slots).isNotNull();
            assertThat(slots.tryAcquire(2, 5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            slots.release(2);
        } finally {
            strategy.shutdown();
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void rejectedChildBeforeStartRollsBackBudgetAndAppSlot(boolean serial, @TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var turns = new AtomicInteger();
        var busyReplies = new AtomicInteger();
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                int turn = turns.getAndIncrement();
                if (turn > 0 && "BUSY".equals(toolResult(request, turn * 2 + 1).path("code").asString())) {
                    busyReplies.incrementAndGet();
                }
                var call = turn == 2 ? function("stop", "unknown_tool", "{}")
                        : function("delegate-" + turn, "delegate", "{\"jobs\":[{\"role\":\"PLANNER\"}]}");
                byte[] body = SingleAgentTools.JSON.writeValueAsBytes(completion("tool_calls", List.of(call)));
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var provider = new PlanningProvider("openai", "http://127.0.0.1:"
                + server.getAddress().getPort() + "/v1", MODEL, "fixture-secret");
        var strategy = new MultiAgentPlanningStrategy(provider,
                new TraceRecorder(false, directory.toString(), Duration.ofDays(1)));
        W11Executor.configure(strategy, serial);
        try (var executor = (ExecutorService) ReflectionTestUtils.getField(strategy, "children")) {
            assertThat(executor).isNotNull();
            executor.shutdown();
            var now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT,
                    now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            assertThat(strategy.execute(snapshot(1, 91237, 540), context)).isNull();
            assertThat(turns.get()).isEqualTo(3);
            assertThat(busyReplies.get()).isEqualTo(2);
            assertThat((Integer) ReflectionTestUtils.invokeMethod(context, "delegations")).isZero();
            var slots = (java.util.concurrent.Semaphore) ReflectionTestUtils.getField(strategy, "slots");
            assertThat(slots).isNotNull();
            assertThat(slots.availablePermits()).isEqualTo(policy.multiAgentPolicy().appSlots());
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }
}
