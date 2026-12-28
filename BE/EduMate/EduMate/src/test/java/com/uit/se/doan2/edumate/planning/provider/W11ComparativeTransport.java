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
import java.util.concurrent.ConcurrentSkipListSet;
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
    private final ConcurrentSkipListSet<String> wireContracts = new ConcurrentSkipListSet<>();
    private W11CampaignProxyFixture campaign;
    private boolean external;
    private final java.util.concurrent.ConcurrentLinkedQueue<Map<String, String>> nativeTools =
            new java.util.concurrent.ConcurrentLinkedQueue<>();

    public W11ComparativeTransport(PlanningStrategyType type) throws IOException {
        this.type = type;
        if (System.getenv("W11_EXTERNAL_GUARD_URL") != null
                && !"1".equals(System.getenv("W11_EXTERNAL_REHEARSAL"))) {
            server = null;
            return;
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(threads);
        server.createContext("/v1/chat/completions", this::answer);
        server.start();
        if ("1".equals(System.getenv("W11_EXTERNAL_REHEARSAL"))) {
            java.nio.file.Files.writeString(java.nio.file.Path.of(System.getenv("W11_DIR"),
                    "native-upstream-port"), Integer.toString(server.getAddress().getPort()),
                    java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }

    public PlanningProvider provider(TraceRecorder trace) {
        var provider = new PlanningProvider("openai", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                MODEL, "scripted-fixture-key");
        provider.setTraceRecorder(trace);
        return provider;
    }

    public PlanningProvider provider(TraceRecorder trace, String attempt, int configuration) throws IOException {
        String endpoint = System.getenv("W11_EXTERNAL_GUARD_URL");
        if (endpoint != null && !endpoint.isBlank()) {
            if (configuration != 2 || !"C01-E2".equals(attempt)
                    || !endpoint.matches("http://127\\.0\\.0\\.1:[0-9]{1,5}/v1")) {
                throw new IllegalArgumentException("Invalid external guard binding");
            }
            String model = System.getenv("W11_EXTERNAL_MODEL");
            String campaignId = System.getenv("W11_EXTERNAL_CAMPAIGN");
            if (model == null || model.isBlank() || campaignId == null || campaignId.isBlank()) {
                throw new IllegalArgumentException("Missing external guard identity");
            }
            external = true;
            var caller = new W11CampaignCaller(endpoint, campaignId, "T06-SOL-01", dispatches::add, nativeTools);
            var provider = new PlanningProvider("openai", endpoint, model, "guard-only", "", "", 3, caller);
            provider.setTraceRecorder(trace);
            return provider;
        }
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
        if (external) {
            java.nio.file.Files.writeString(java.nio.file.Path.of(System.getenv("W11_DIR"),
                    "native-dispatch-ids.json"), SingleAgentTools.JSON.writeValueAsString(dispatches),
                    java.nio.file.StandardOpenOption.CREATE_NEW);
            java.nio.file.Files.writeString(java.nio.file.Path.of(System.getenv("W11_DIR"),
                    "native-tool-ids.json"), SingleAgentTools.JSON.writeValueAsString(nativeTools),
                    java.nio.file.StandardOpenOption.CREATE_NEW);
            var validate = nativeTools.stream().filter(e -> "issued".equals(e.get("kind"))
                    && "validate_plan".equals(e.get("tool"))).map(e -> e.get("id")).toList();
            var returned = nativeTools.stream().filter(e -> "returned".equals(e.get("kind")))
                    .map(e -> e.get("id")).toList();
            assertThat(validate).isNotEmpty().anyMatch(returned::contains);
            assertThat(nativeTools).anyMatch(e -> "issued".equals(e.get("kind"))
                    && "submit_plan".equals(e.get("tool")));
            assertThat(dispatches).isNotEmpty().hasSizeLessThanOrEqualTo(12).doesNotHaveDuplicates();
            return;
        }
        assertThat(failure.get()).isNull();
        assertThat(calls.get()).isEqualTo(expected);
        if (campaign != null) {
            campaign.verify(expected, List.copyOf(dispatches));
        }
    }

    public int issuedCount() {
        return dispatches.size();
    }

    public List<String> wireContracts() {
        return List.copyOf(wireContracts);
    }

    private void captureWireContract(JsonNode request) {
        var prompt = request.path("messages").get(0);
        assertThat(prompt.path("role").asString()).isIn("system", "developer");
        var projection = SingleAgentTools.JSON.createObjectNode();
        projection.set("prompt", prompt);
        for (String field : List.of("tools", "max_tokens", "max_completion_tokens", "n",
                "parallel_tool_calls", "tool_choice", "response_format")) {
            if (request.has(field)) {
                projection.set(field, request.get(field));
            }
        }
        wireContracts.add(projection.toString());
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            try {
                var request = SingleAgentTools.JSON.readTree(exchange.getRequestBody());
                int call = calls.incrementAndGet();
                if (campaign != null) {
                    dispatches.add(exchange.getRequestHeaders().getFirst("x-dispatch-id"));
                    if (type == PlanningStrategyType.SINGLE_AGENT || type == PlanningStrategyType.MULTI_AGENT) {
                        captureWireContract(request);
                    }
                }
                assertThat(allocations).isNotNull();
                var response = switch (type) {
                    case WORKFLOW -> completion("stop", Map.of("role", "assistant", "content", allocations));
                    case SINGLE_AGENT -> single(request, call);
                    case MULTI_AGENT -> multi(request);
                    default -> throw new IllegalStateException("Unexpected E0 dispatch");
                };
                if ("1".equals(System.getenv("W11_EXTERNAL_REHEARSAL"))) {
                    var adjusted = new java.util.HashMap<String, Object>(response);
                    adjusted.put("model", System.getenv("W11_EXTERNAL_MODEL"));
                    response = adjusted;
                }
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
        if ("1".equals(System.getenv("W11_EXTERNAL_REHEARSAL"))) {
            return switch (call) {
                case 1 -> tool("valid", VALIDATE, allocations);
                case 2 -> {
                    var messages = request.path("messages");
                    var result = messages.get(messages.size() - 1);
                    assertThat(result.path("role").asString()).isEqualTo("tool");
                    assertThat(result.path("tool_call_id").asString()).isEqualTo("valid");
                    yield tool("submit", SUBMIT, json(Map.of(REF, ref(lastTool(request)))));
                }
                default -> throw new IllegalStateException("Unexpected rehearsal turn");
            };
        }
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
        if (server != null) {
            server.stop(0);
        }
        threads.close();
    }
}
