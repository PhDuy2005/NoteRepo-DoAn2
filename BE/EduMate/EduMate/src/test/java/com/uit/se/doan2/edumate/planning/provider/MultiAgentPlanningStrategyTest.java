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
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.turn;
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

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;


class MultiAgentPlanningStrategyTest {
    private static final String HOST = "127.0.0.1";
    private static final String CHAT_PATH = "/v1/chat/completions";
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String APPLICATION_JSON = "application/json";
    private static final String REPORT_CRITIQUE = "report_critique";
    private static final String TOOL_CALLS = "tool_calls";
    private static final String PLANNER_JOB = "{\"jobs\":[{\"role\":\"PLANNER\"}]}";
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"500,PROVIDER_FAILED", "200,PROTOCOL_ERROR",
            "200,HISTORY_LIMIT", "200,RESPONSE_LIMIT", "200,STEP_LIMIT", "200,CALLBACK_LIMIT"})
    void nativeFailureReasonSurvivesIntoAllowlistedTrace(int status, String expected, @TempDir Path directory)
            throws Exception {
        var server = HttpServer.create(new InetSocketAddress(HOST, 0), 0);
        server.createContext(CHAT_PATH, exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                List<Map<String, ?>> calls = "CALLBACK_LIMIT".equals(expected)
                        ? List.of(function("call", DELEGATE, PLANNER_JOB)) : List.of();
                byte[] body = status == 500 ? "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8)
                        : SingleAgentTools.JSON.writeValueAsBytes(completion("stop", calls));
                exchange.getResponseHeaders().add(CONTENT_TYPE, APPLICATION_JSON);
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var traceContext = trace.start(new TraceVersions("fixture", null, MODEL));
        var provider = provider(server);
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, now,
                    now.plusSeconds(15), now.plusSeconds(20));
            var agent = policy.agentPolicy();
            var multi = policy.multiAgentPolicy();
            var limitedAgent = new com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy(
                    agent.version(), agent.maxSteps(), agent.maxOutputTokens(), agent.maxToolBytes(),
                    "HISTORY_LIMIT".equals(expected) ? 1 : agent.maxHistoryBytes(),
                    "RESPONSE_LIMIT".equals(expected) ? 1 : agent.maxResponseBytes(), agent.maxAllocations(),
                    agent.maxCandidates(), agent.repeatThreshold(), agent.cycleRepetitions());
            var limitedMulti = new com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.MultiAgentPolicy(
                    multi.version(), "STEP_LIMIT".equals(expected) ? 0 : multi.maxModelCalls(),
                    "CALLBACK_LIMIT".equals(expected) ? 0 : multi.maxToolCalls(), multi.maxDelegations(),
                    multi.maxSupervisorTurns(), multi.maxPlannerTurns(), multi.maxCriticTurns(),
                    multi.maxPlannerDelegations(), multi.maxCriticDelegations(), multi.appSlots());
            policy = new com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy(policy.strategy(),
                    policy.acceptedAt(), policy.computeDeadline(), policy.executionDeadline(), policy.repairCap(),
                    policy.provider(), policy.model(), policy.routeIdentity(), policy.promptVersion(),
                    policy.promptHash(), policy.rulesVersion(), limitedAgent, limitedMulti);
            var context = new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
            assertThat(strategy.execute(snapshot(1, 91237, 540), context)).isNull();
            assertThat((String) org.springframework.test.util.ReflectionTestUtils.invokeMethod(context, "stopReason"))
                    .isEqualTo(expected);
            var lines = java.nio.file.Files.readString(directory.resolve(traceContext.id() + ".jsonl"));
            assertThat(lines).doesNotContain("fixture-secret");
            if (!"CALLBACK_LIMIT".equals(expected)) {
                assertThat(lines).contains("\"type\":\"agent_stop\"", "\"error\":\"" + expected + "\"");
            }
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }
    @Test
    void failedCriticStopsBeforeSupervisorCanSubmit(@TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress(HOST, 0), 0);
        var requests = new AtomicInteger();
        server.createContext(CHAT_PATH, exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                int turn = requests.getAndIncrement();
                String name;
                String args;
                if (turn == 0) {
                    name = DELEGATE;
                    args = PLANNER_JOB;
                } else if (turn == 1) {
                    name = VALIDATE;
                    args = allocation(540, 600);
                } else if (turn == 2) {
                    var first = toolResult(request, 3).path("results").get(0).asString();
                    var result = SingleAgentTools.JSON.readTree(first);
                    name = DELEGATE;
                    args = SingleAgentTools.JSON.writeValueAsString(Map.of("jobs",
                            List.of(Map.of(ROLE, "CRITIC", REF, result.path(REF).asString()))));
                } else {
                    name = REPORT_CRITIQUE;
                    args = "{\"candidateRef\":\"c_unknown\",\"observation\":\"NONE\"}";
                }
                var body = SingleAgentTools.JSON.writeValueAsBytes(completion(TOOL_CALLS,
                        List.of(function("call" + turn, name, args))));
                exchange.getResponseHeaders().add(CONTENT_TYPE, APPLICATION_JSON);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var provider = provider(server);
        var trace = new TraceRecorder(false, directory.toString(), Duration.ofDays(1));
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, now,
                    now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            assertThat(strategy.execute(snapshot(1, 91237, 540), context)).isNull();
            assertThat(requests.get()).isEqualTo(4);
            var candidates = org.springframework.test.util.ReflectionTestUtils.invokeMethod(context, "candidates");
            assertThat((List<?>) candidates).hasSize(1);
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }
    @Test
    void criticBusinessErrorsAreDelegationFailuresButPlannerValidationIsRecoverable() {
        assertThat(MultiAgentChildResults.successful(REPORT_CRITIQUE, "{\"code\":\"INVALID_ARGUMENTS\"}"))
                .isFalse();
        assertThat(MultiAgentChildResults.successful(REPORT_CRITIQUE, "{\"code\":\"UNKNOWN_CANDIDATE\"}"))
                .isFalse();
        assertThat(MultiAgentChildResults.successful(REPORT_CRITIQUE, "{\"code\":\"OK\"}"))
                .isTrue();
        assertThat(MultiAgentChildResults.successful("validate_plan", "{\"code\":\"INVALID_ARGUMENTS\"}"))
                .isTrue();
    }
    private static final String DELEGATE = "delegate";
    private static final String ROLE = "role";
    private static final String START_NS = "start_ns";
    private static final String END_NS = "end_ns";

    private static PlanningProvider provider(HttpServer server) {
        String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        return new PlanningProvider("openai", endpoint, MODEL, "fixture-secret");
    }

    private static void awaitOverlap(java.util.concurrent.CountDownLatch gate) {
        gate.countDown();
        try {
            if (!gate.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                throw new IllegalStateException("no overlap");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void rejectsMalformedNativeBatchBeforeAnyDelegation(@TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress(HOST, 0), 0);
        var requests = new AtomicInteger();
        server.createContext(CHAT_PATH, exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                requests.incrementAndGet();
                var response = completion(TOOL_CALLS, List.of(
                        function("a", DELEGATE, PLANNER_JOB),
                        function("b", SUBMIT, "{\"candidateRef\":\"c_bad\"}")));
                byte[] body = SingleAgentTools.JSON.writeValueAsBytes(response);
                exchange.getResponseHeaders().add(CONTENT_TYPE, APPLICATION_JSON);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var trace = new TraceRecorder(false, directory.toString(), Duration.ofDays(1));
        var provider = provider(server);
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(
                    PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            var result = strategy.execute(snapshot(1, 91237, 540), context);
            assertThat(result).isNull();
            assertThat(requests.get()).isEqualTo(1);
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void shutdownDuringChildRequestCannotRegisterLateCandidate(boolean serial, @TempDir Path directory)
            throws Exception {
        try (var serverThreads = java.util.concurrent.Executors.newCachedThreadPool();
                var runner = java.util.concurrent.Executors.newSingleThreadExecutor()) {
        var server = HttpServer.create(new InetSocketAddress(HOST, 0), 0);
        var childStarted = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var turns = new AtomicInteger();
        server.setExecutor(serverThreads);
        server.createContext(CHAT_PATH, exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                int turn = turns.getAndIncrement();
                if (turn != 0) {
                    childStarted.countDown();
                    try {
                        release.await(5, java.util.concurrent.TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                String name = turn == 0 ? "delegate" : VALIDATE;
                String args = turn == 0 ? PLANNER_JOB : allocation(540, 600);
                var tool = function("call" + turn, name, args);
                byte[] body = SingleAgentTools.JSON.writeValueAsBytes(
                        completion(TOOL_CALLS, List.of(tool)));
                exchange.getResponseHeaders().add(CONTENT_TYPE, APPLICATION_JSON);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        var trace = new TraceRecorder(false, directory.toString(), Duration.ofDays(1));
        var provider = provider(server);
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(
                    PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(10), now.plusSeconds(15));
            var context = new PlanningExecutionContext(policy, null, Clock.systemUTC());
            W11Executor.configure(strategy, serial);
            var result = runner.submit(() -> strategy.execute(snapshot(1, 91237, 540), context));
            assertThat(childStarted.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            strategy.shutdown();
            release.countDown();
            assertThat(result.get(10, java.util.concurrent.TimeUnit.SECONDS)).isNull();
            assertThat(turns.get()).isEqualTo(2);
            var candidates = org.springframework.test.util.ReflectionTestUtils
                    .invokeMethod(context, "candidates");
            assertThat((List<?>) candidates).isEmpty();
            W11Executor.checkReleased(strategy, policy.multiAgentPolicy().appSlots());
        } finally {
            release.countDown();
            strategy.shutdown();
            server.stop(0);
        }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void plannerRepairAndCriticOverlapAtTransport(boolean serial, @TempDir Path directory) throws Exception {
        try (var executor = java.util.concurrent.Executors.newCachedThreadPool()) {
        var server = HttpServer.create(new InetSocketAddress(HOST, 0), 0);
        server.setExecutor(executor);
        var supervisorTurns = new AtomicInteger();
        var plannerTurns = new AtomicInteger();
        var gate = new java.util.concurrent.CountDownLatch(2);
        var criticFinished = new java.util.concurrent.CountDownLatch(1);
        var candidate = new java.util.concurrent.atomic.AtomicReference<String>();
        server.createContext(CHAT_PATH, exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                String system = request.path("messages").get(0).path("content").asString();
                String name;
                String args;
                if (system.startsWith("Delegate planning")) {
                    int turn = supervisorTurns.getAndIncrement();
                    if (turn == 0) {
                        name = DELEGATE;
                        args = PLANNER_JOB;
                    } else if (turn == 1) {
                        var first = toolResult(request, 3);
                        var result = SingleAgentTools.JSON.readTree(first.path("results").get(0).asString());
                        candidate.set(result.path(REF).asString());
                        name = DELEGATE;
                        var planner = Map.of(ROLE, "PLANNER", REF, candidate.get());
                        var critic = Map.of(ROLE, "CRITIC", REF, candidate.get());
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of("jobs", List.of(planner, critic)));
                    } else {
                        name = SUBMIT;
                        args = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, candidate.get()));
                    }
                } else if (system.startsWith("Use snapshot")) {
                    int turn = plannerTurns.getAndIncrement();
                    if (turn == 1 && !serial) {
                        awaitOverlap(gate);
                        try {
                            if (!criticFinished.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                                throw new IllegalStateException("critic did not finish");
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(e);
                        }
                    }
                    name = VALIDATE;
                    args = allocation(turn == 0 ? 540 : 600, turn == 0 ? 600 : 660);
                } else {
                    if (!serial) {
                        awaitOverlap(gate);
                    }
                    name = REPORT_CRITIQUE;
                    args = SingleAgentTools.JSON.writeValueAsString(
                            Map.of(REF, candidate.get(), "observation", "BALANCE"));
                }
                var call = function(java.util.UUID.randomUUID().toString(), name, args);
                byte[] response = SingleAgentTools.JSON.writeValueAsBytes(
                        completion(TOOL_CALLS, List.of(call)));
                exchange.getResponseHeaders().add(CONTENT_TYPE, APPLICATION_JSON);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1)) {
            @Override
            public void record(TraceContext context, String type, String status, Map<String, Object> metadata) {
                super.record(context, type, status, metadata);
                // Writing the HTTP response does not mean the client has finished measuring it.
                if ("transport_span".equals(type) && "critic".equals(metadata.get(ROLE))) {
                    criticFinished.countDown();
                }
            }
        };
        var traceContext = trace.start(new TraceVersions("fixture", null, MODEL));
        var provider = provider(server);
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(
                    PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(15), now.plusSeconds(20));
            var context = new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
            W11Executor.configure(strategy, serial);
            var result = strategy.execute(snapshot(1, 91237, 540), context);
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(result.allocations()).singleElement().satisfies(a -> {
                assertThat(a.start().toLocalTime()).isEqualTo(java.time.LocalTime.of(9, 0));
                assertThat(a.end().toLocalTime()).isEqualTo(java.time.LocalTime.of(10, 0));
            });
            W11Executor.checkReleased(strategy, policy.multiAgentPolicy().appSlots());
            assertThat(gate.getCount()).isEqualTo(serial ? 2 : 0);
            assertThat((Integer) org.springframework.test.util.ReflectionTestUtils
                    .invokeMethod(context, "delegations")).isEqualTo(3);
            assertThat((Integer) org.springframework.test.util.ReflectionTestUtils
                    .invokeMethod(context, "modelCalls")).isEqualTo(6);
            var events = java.nio.file.Files.readAllLines(directory.resolve(traceContext.id() + ".jsonl"))
                    .stream().map(SingleAgentTools.JSON::readTree)
                    .filter(e -> e.path("type").asString().equals("transport_span")).toList();
            var spans = events.stream().map(e -> Map.of(ROLE, e.path(ROLE).asString(),
                    START_NS, e.path(START_NS).asLong(), END_NS, e.path(END_NS).asLong())).toList();
            var output = System.getenv("W11_DIR");
            var file = output == null ? Path.of("build", serial ? "w11-e3.json" : "w64-overlap-spans.json")
                    : Path.of(output, serial ? "e3.json" : "e4.json");
            java.nio.file.Files.writeString(file,
                    SingleAgentTools.JSON.writeValueAsString(spans));
            var critic = events.stream().filter(e -> e.path(ROLE).asString().equals("critic"))
                    .findFirst().orElseThrow();
            var overlaps = events.stream().filter(e -> e.path(ROLE).asString().equals("planner"))
                    .anyMatch(e -> e.path(START_NS).asLong() < critic.path(END_NS).asLong()
                            && critic.path(START_NS).asLong() < e.path(END_NS).asLong());
            assertThat(events.stream().filter(e -> e.path(ROLE).asString().equals("planner")).count()).isEqualTo(2);
            if (serial) {
                assertThat(overlaps).isFalse();
                assertThat(events.stream().filter(e -> e.path(ROLE).asString().equals("planner"))
                        .allMatch(e -> e.path(END_NS).asLong() <= critic.path(START_NS).asLong())).isTrue();
                return;
            }
            assertThat(overlaps).withFailMessage("transport spans role/start_ns/end_ns: %s", events.stream()
                    .map(e -> Map.of(ROLE, e.path(ROLE).asString(),
                            START_NS, e.path(START_NS).asLong(), END_NS, e.path(END_NS).asLong()))
                    .toList()).isTrue();
            assertThat(events.stream().filter(e -> e.path(ROLE).asString().equals("planner"))
                    .anyMatch(e -> e.path(START_NS).asLong() < critic.path(END_NS).asLong()
                            && critic.path(END_NS).asLong() < e.path(END_NS).asLong())).isTrue();
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
        }
    }

    @Test
    void defaultPlannerBudgetAllowsThreeReadsBeforeValidationAndSubmission(@TempDir Path directory) throws Exception {
        var server = HttpServer.create(new InetSocketAddress(HOST, 0), 0);
        var requests = new AtomicInteger();
        var plannerReads = List.of("read_demand", "read_capacity", "read_baseline");
        server.createContext(CHAT_PATH, exchange -> {
            try (exchange) {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                int turn = requests.getAndIncrement();
                String name;
                String args;
                if (turn == 0) {
                    name = DELEGATE;
                    args = PLANNER_JOB;
                } else if (turn <= plannerReads.size()) {
                    name = plannerReads.get(turn - 1);
                    args = "{}";
                } else if (turn == plannerReads.size() + 1) {
                    name = VALIDATE;
                    args = allocation(540, 600);
                } else {
                    var delegated = toolResult(request, 3);
                    var plannerResult = SingleAgentTools.JSON.readTree(delegated.path("results").get(0).asString());
                    name = SUBMIT;
                    args = SingleAgentTools.JSON.writeValueAsString(Map.of(REF, plannerResult.path(REF).asString()));
                }
                var call = function(turn == 0 ? "SimulatedPrivateMarker927" : "call" + turn, name, args);
                byte[] response = SingleAgentTools.JSON.writeValueAsBytes(
                        completion(TOOL_CALLS, List.of(call)));
                exchange.getResponseHeaders().add(CONTENT_TYPE, APPLICATION_JSON);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var traceContext = trace.start(new TraceVersions("fixture", null, MODEL));
        var provider = provider(server);
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            var now = Instant.now();
            var policy = provider.currentPolicy(
                    PlanningStrategyType.MULTI_AGENT, now, now.plusSeconds(15), now.plusSeconds(20));
            assertThat(policy.multiAgentPolicy().maxPlannerTurns()).isEqualTo(6);
            var context = new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
            var result = strategy.execute(snapshot(1, 91237, 540), context);
            assertThat(result).isNotNull();
            assertThat(result.valid()).isTrue();
            assertThat(requests.get()).isEqualTo(6);
            var lines = java.nio.file.Files.readString(directory.resolve(traceContext.id() + ".jsonl"));
            assertThat(lines).contains("\"type\":\"transport_span\"", "\"parent_id\"",
                    "\"role\":\"planner\"")
                    .doesNotContain("fixture-secret", "candidateRef", "SimulatedPrivateMarker927");
            var events = lines.lines().map(SingleAgentTools.JSON::readTree)
                    .filter(event -> "tool_call".equals(event.path("type").asString())).toList();
            assertThat(events).hasSize(6);
            assertThat((Integer) org.springframework.test.util.ReflectionTestUtils.invokeMethod(context, "toolCalls"))
                    .isEqualTo(events.size());
            assertThat(events).allSatisfy(event -> {
                assertThat(event.path("status").asString()).isEqualTo("started");
                assertThat(event.path("invocation_id").asString()).isNotEmpty();
                assertThat(event.path("tool").asString()).isNotEmpty();
            });
        } finally {
            strategy.shutdown();
            server.stop(0);
        }
    }
}
