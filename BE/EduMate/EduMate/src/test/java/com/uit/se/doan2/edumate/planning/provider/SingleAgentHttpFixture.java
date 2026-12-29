package com.uit.se.doan2.edumate.planning.provider;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.TaskDemand;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

final class SingleAgentHttpFixture implements AutoCloseable {
    static final String DEMAND = "read_demand";
    static final String CAPACITY = "read_capacity";
    static final String BASELINE = "read_baseline";
    static final String VALIDATE = "validate_plan";
    static final String SUBMIT = "submit_plan";
    static final String REF = "candidateRef";
    static final String EMPTY = "{}";
    static final String MODEL = "fixture-model";
    private static final String OPENAI = "openai";

    private final HttpServer server;
    private final List<JsonNode> requests = Collections.synchronizedList(new ArrayList<>());
    private final List<Function<JsonNode, Map<String, ?>>> script;
    private final PlanningProvider provider;

    SingleAgentHttpFixture(List<Function<JsonNode, Map<String, ?>>> script) throws IOException {
        this.script = List.copyOf(script);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", this::answer);
        server.start();
        provider = new PlanningProvider(OPENAI,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1", MODEL, "fixture-secret");
    }

    PlanningEngine.Result execute(TraceRecorder trace, TraceContext traceContext, int repairCap, AgentPolicy limits) {
        return execute(trace, traceContext, repairCap, limits, snapshot(1, 91237, 540));
    }

    PlanningEngine.Result execute(TraceRecorder trace, TraceContext traceContext, int repairCap, AgentPolicy limits,
            PlanningSnapshot snapshot) {
        return execute(trace, traceContext, repairCap, limits, snapshot, Clock.systemUTC());
    }

    PlanningEngine.Result execute(TraceRecorder trace, TraceContext traceContext, int repairCap, AgentPolicy limits,
            PlanningSnapshot snapshot, Clock clock) {
        var now = clock.instant();
        var policy = new PlanningRunPolicy(PlanningStrategyType.SINGLE_AGENT, now, now.plusSeconds(15),
                now.plusSeconds(20), repairCap, OPENAI, MODEL, "fixture",
                SingleAgentPlanningStrategy.PROMPT_VERSION, SingleAgentPlanningStrategy.promptHash(),
                PlanningEngine.RULES_VERSION, limits);
        return new SingleAgentPlanningStrategy(provider, trace).execute(
                snapshot, new PlanningExecutionContext(policy, traceContext, clock));
    }

    PlanningProvider provider() {
        return provider;
    }

    List<JsonNode> requests() {
        return List.copyOf(requests);
    }

    PlanningEngine.Result executeMultiAgent(TraceRecorder trace, TraceContext traceContext) {
        var now = Instant.now();
        var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT,
                now, now.plusSeconds(15), now.plusSeconds(20));
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            return strategy.execute(snapshot(1, 91237, 540),
                    new PlanningExecutionContext(policy, traceContext, Clock.systemUTC()));
        } finally {
            strategy.shutdown();
        }
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
            int index = requests.size();
            requests.add(request);
            if (index >= script.size()) {
                exchange.sendResponseHeaders(500, -1);
                return;
            }
            byte[] bytes = SingleAgentTools.JSON.writeValueAsBytes(script.get(index).apply(request));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }

    static PlanningSnapshot snapshot(long owner, long taskId, int cutoff) {
        var week = LocalDate.of(2026, 12, 21);
        var monday = week.atStartOfDay();
        return new PlanningSnapshot(owner, week, monday.plusMinutes(cutoff), ZoneOffset.UTC,
                PlanningEngine.RULES_VERSION, 180, 60, "MORNING", List.of(),
                List.of(new TaskDemand(taskId, owner, monday.plusHours(18), 1, 60, 0)), List.of());
    }

    static PlanningSnapshot replanSnapshot() {
        var original = snapshot(1, 91237, 540);
        var protectedRow = new PlanningSnapshot.Allocation(777, 91237,
                original.weekStart().atTime(8, 0), original.weekStart().atTime(8, 30), false, true);
        return new PlanningSnapshot(original.ownerId(), original.weekStart(), original.cutoff(), original.zone(),
                original.rulesVersion(), original.dailyCapMinutes(), original.preferredDurationMinutes(),
                original.preferredPeriod(), original.unavailable(), original.tasks(), List.of(protectedRow));
    }

    static String allocation(int start, int end) {
        return "{\"allocations\":[{\"task\":\"t1\",\"start\":%d,\"end\":%d}]}".formatted(start, end);
    }

    static Function<JsonNode, Map<String, ?>> turn(String id, String tool, String args) {
        return request -> completion("tool_calls", List.of(function(id, tool, args)));
    }

    static Function<JsonNode, Map<String, ?>> submitFrom(String id, int message) {
        return request -> {
            JsonNode result = toolResult(request, message);
            return completion("tool_calls", List.of(function(id, SUBMIT,
                    SingleAgentTools.JSON.writeValueAsString(Map.of(REF, result.path(REF).asString())))));
        };
    }

    static JsonNode toolResult(JsonNode request, int index) {
        return SingleAgentTools.JSON.readTree(request.path("messages").get(index).path("content").asString());
    }

    static Map<String, ?> function(String id, String tool, String args) {
        return Map.of("id", id, "type", "function", "function", Map.of("name", tool, "arguments", args));
    }

    static Map<String, ?> completion(String finish, List<Map<String, ?>> tools) {
        return completion(finish, Map.of("role", "assistant", "content", "untrusted-provider-note",
                "tool_calls", tools));
    }

    static Map<String, ?> completion(String finish, Map<String, ?> message) {
        return Map.of("object", "chat.completion", "id", "fixture-completion", "created", 0, "model", MODEL,
                "choices", List.of(Map.of("index", 0, "finish_reason", finish, "message", message)),
                "usage", Map.of("prompt_tokens", 8, "completion_tokens", 3, "total_tokens", 11));
    }
}
