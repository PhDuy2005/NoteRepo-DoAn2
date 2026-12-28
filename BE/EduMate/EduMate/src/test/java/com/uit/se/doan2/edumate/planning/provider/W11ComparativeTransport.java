package com.uit.se.doan2.edumate.planning.provider;

import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.MODEL;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.REF;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.SUBMIT;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.VALIDATE;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.completion;
import static com.uit.se.doan2.edumate.planning.provider.SingleAgentHttpFixture.function;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningAgentFacts;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/**
 * Loopback protocol witness. The script and rendezvous are identical for both
 * Multi-Agent cells.
 */
public final class W11ComparativeTransport implements AutoCloseable {
    private static final String DELEGATE = "delegate";
    private static final String PLANNER = "PLANNER";
    private static final String CRITIC = "CRITIC";
    private final java.util.concurrent.ExecutorService threads = Executors.newCachedThreadPool();
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger supervisor = new AtomicInteger();
    private final AtomicInteger planner = new AtomicInteger();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final CountDownLatch batch = new CountDownLatch(2);
    private final HttpServer server;
    private final PlanningStrategyType type;
    private volatile String candidate;
    private volatile String allocations;
    private final java.util.concurrent.ConcurrentLinkedQueue<String> dispatches =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    private W11CampaignProxyFixture campaign;

    public W11ComparativeTransport(PlanningStrategyType type) throws IOException {
        this.type = type;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(threads);
        server.createContext("/v1/chat/completions", this::answer);
        server.start();
    }

    public PlanningProvider provider(TraceRecorder trace) {
        var provider = new PlanningProvider("openai", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                MODEL, "scripted-fixture-key");
        provider.setTraceRecorder(trace);
        return provider;
    }

    public PlanningProvider provider(TraceRecorder trace, String attempt, int configuration) throws IOException {
        String root = System.getenv("W11_CAMPAIGN_ROOT");
        if (root == null || root.isBlank()) {
            return provider(trace);
        }
        campaign = new W11CampaignProxyFixture(root, attempt, "E" + configuration, server.getAddress().getPort(),
                MODEL);
        var provider = campaign.provider(MODEL);
        provider.setTraceRecorder(trace);
        return provider;
    }

    public static MultiAgentPlanningStrategy multi(PlanningProvider provider, TraceRecorder trace, boolean serial) {
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        W11Executor.configure(strategy, serial);
        return strategy;
    }

    public void prepare(PlanningSnapshot snapshot) {
        var aliases = type == PlanningStrategyType.WORKFLOW ? snapshot.tasks()
                : PlanningAgentFacts.demands(snapshot).stream().map(PlanningAgentFacts.Demand::task).toList();
        var editable = PlanningEngine.generate(snapshot).allocations().stream()
                .filter(a -> !snapshot.protectedAllocations().contains(a))
                .map(a -> {
                    int index = aliases.stream().map(PlanningSnapshot.TaskDemand::id).toList().indexOf(a.taskId());
                    assertThat(index).isNotNegative();
                    var origin = snapshot.weekStart().atStartOfDay();
                    return Map.of("task", "t" + (index + 1), "start", Duration.between(origin, a.start()).toMinutes(),
                            "end", Duration.between(origin, a.end()).toMinutes());
                }).toList();
        allocations = json(Map.of("allocations", editable));
    }

    public void verify(int expected) throws IOException {
        assertThat(failure.get()).isNull();
        assertThat(calls.get()).isEqualTo(expected);
        if (campaign != null) {
            campaign.verify(expected, List.copyOf(dispatches));
        }
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            try {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                int call = calls.incrementAndGet();
                if (campaign != null) {
                    dispatches.add(exchange.getRequestHeaders().getFirst("x-dispatch-id"));
                }
                assertThat(allocations).isNotNull();
                var response = switch (type) {
                    case WORKFLOW -> completion("stop", Map.of("role", "assistant", "content", allocations));
                    case SINGLE_AGENT -> single(request, call);
                    case MULTI_AGENT -> multi(request);
                    default -> throw new IllegalStateException("Unexpected E0 dispatch");
                };
                byte[] body = SingleAgentTools.JSON.writeValueAsBytes(response);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            } catch (AssertionError | RuntimeException | InterruptedException error) {
                failure.compareAndSet(null, error);
                exchange.sendResponseHeaders(500, -1);
            }
        }
    }

    private Map<String, ?> single(JsonNode request, int call) {
        return switch (call) {
            case 1 -> tool("bad", VALIDATE, "{");
            case 2 -> {
                assertThat(lastTool(request).path("code").asString()).isEqualTo("INVALID_ARGUMENTS");
                yield tool("valid", VALIDATE, allocations);
            }
            case 3 -> tool("submit", SUBMIT, json(Map.of(REF, ref(lastTool(request)))));
            default -> throw new IllegalStateException("Unexpected Single-Agent turn");
        };
    }

    private Map<String, ?> multi(JsonNode request) throws InterruptedException {
        String system = request.path("messages").get(0).path("content").asString();
        if (system.startsWith("Delegate planning")) {
            return supervisor(request);
        }
        if (system.startsWith("Use snapshot")) {
            assertTools(request, VALIDATE, SUBMIT, DELEGATE);
            int turn = planner.incrementAndGet();
            if (turn == 2) {
                rendezvous();
            }
            return tool("planner-" + turn, VALIDATE, allocations);
        }
        assertThat(system).startsWith("Report one structured");
        assertTools(request, "report_critique", SUBMIT, DELEGATE);
        rendezvous();
        return tool("critic", "report_critique", json(Map.of(REF, candidate, "observation", "BALANCE")));
    }

    private Map<String, ?> supervisor(JsonNode request) {
        assertTools(request, DELEGATE, VALIDATE, "report_critique");
        return switch (supervisor.incrementAndGet()) {
            case 1 -> tool("initial", DELEGATE, json(Map.of("jobs", List.of(Map.of("role", PLANNER)))));
            case 2 -> {
                candidate = ref(child(lastTool(request), 0));
                yield tool("batch", DELEGATE, json(Map.of("jobs",
                        List.of(Map.of("role", PLANNER, REF, candidate), Map.of("role", CRITIC, REF, candidate)))));
            }
            case 3 -> {
                var results = lastTool(request);
                assertThat(ref(child(results, 0))).isNotBlank();
                assertThat(child(results, 1).path("code").asString()).isEqualTo("OK");
                yield tool("final", SUBMIT, json(Map.of(REF, candidate)));
            }
            default -> throw new IllegalStateException("Unexpected Supervisor turn");
        };
    }

    private void rendezvous() throws InterruptedException {
        batch.countDown();
        // Serial repair reaches the timeout before Critic is dispatched. Parallel
        // children release each other.
        batch.await(2, TimeUnit.SECONDS);
    }

    private static JsonNode child(JsonNode batchResult, int index) {
        return SingleAgentTools.JSON.readTree(batchResult.path("results").get(index).asString());
    }

    private static JsonNode lastTool(JsonNode request) {
        var messages = request.path("messages");
        return SingleAgentHttpFixture.toolResult(request, messages.size() - 1);
    }

    private static void assertTools(JsonNode request, String required, String... forbidden) {
        var names = request.path("tools").valueStream().map(t -> t.path("function").path("name").asString())
                .collect(Collectors.toSet());
        assertThat(names).contains(required).doesNotContain(forbidden);
    }

    private static String ref(JsonNode result) {
        String value = result.path(REF).asString();
        assertThat(value).startsWith("c_");
        return value;
    }

    private static Map<String, ?> tool(String call, String name, String arguments) {
        return completion("tool_calls", List.of(function(call, name, arguments)));
    }

    private static String json(Object data) {
        return SingleAgentTools.JSON.writeValueAsString(data);
    }

    @Override
    public void close() {
        if (campaign != null) {
            campaign.close();
        }
        server.stop(0);
        threads.close();
    }
}
