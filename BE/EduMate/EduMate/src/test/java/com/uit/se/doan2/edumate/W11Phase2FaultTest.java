package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.W11Oracle.Row;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

@EnabledIfEnvironmentVariable(named = "W11_DIR", matches = ".+")
class W11Phase2FaultTest extends W11Phase2Harness {
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"E13-timeout", "E13-429", "E14-json", "E14-id", "E15", "E16", "E29"})
    void workflow(String name) throws Exception {
        setup(name, 60);
        tasks.patch(user, task, version(), TITLE, Map.of(TITLE, MARKER));
        var requests = new CopyOnWriteArrayList<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(429, -1);
            }
        });
        server.start();
        var provider = name.endsWith("429") ? new PlanningProvider("openai",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "offline", "fixture-key")
                : new PlanningProvider((role, payload, deadline) -> {
                    requests.add(payload);
                    return reply(name, requests.size());
                });
        var directory = Path.of(System.getenv("W11_DIR"), name);
        long run;
        try {
            run = scripted(name, directory, provider, PlanningStrategyType.WORKFLOW);
        } finally {
            server.stop(0);
        }
        var terminal = JSON.readTree(jdbc.queryForObject(TERMINAL, String.class, run));
        var result = draft(name, run, input, 60);
        assertThat(active()).isNull();
        boolean fallback = name.startsWith("E13") || name.equals("E16");
        int calls = fallback ? 4 : name.equals("E29") ? 1 : 2;
        assertThat(requests).hasSize(calls);
        assertThat(terminal.path("outcome").asString()).isEqualTo(fallback ? "FALLBACK" : "SUCCESS");
        assertThat(terminal.path("modelCalls").asInt()).isEqualTo(calls);
        assertThat(terminal.path("verifiedCandidates").asInt()).isEqualTo(fallback ? 0 : 1);
        assertThat(terminal.path("repairs").asInt()).isEqualTo(calls - 1);
        var api = http(user, get(path(revision)), 200);
        assertThat(api.path("sessions").get(0).path("source").asString()).isEqualTo(fallback ? "RULE_BASED" : "AI");
        assertThat(result).hasSize(1);
        verifyOverlap(name);
        inspect(name, requests, directory);
        safe(Files.readString(save(name + "-export.json", List.of(name, terminal, calls, result))));
    }

    private static void inspect(String name, List<String> requests, Path directory) throws Exception {
        requests.forEach(W11Phase2FaultTest::safe);
        try (var files = Files.list(directory)) {
            var paths = files.filter(p -> p.toString().endsWith(".jsonl")).toList();
            assertThat(paths).hasSize(1);
            for (var path : paths) {
                String events = Files.readString(path);
                safe(events);
                if (name.equals("E15")) {
                    assertThat(events).contains("BREAK_OR_OVERLAP", "rejected_by_validator");
                }
            }
        }
    }

    private long scripted(String name, Path directory, PlanningProvider provider, PlanningStrategyType type)
            throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        provider.setTraceRecorder(trace);
        var old = ReflectionTestUtils.getField(runs, PROVIDER);
        long run;
        try {
            ReflectionTestUtils.setField(runs, PROVIDER, provider);
            ReflectionTestUtils.setField(runs, STRATEGY, type);
            run = enqueue(GENERATE, name, 202).path(RUN_ID).asLong();
            poll(provider, trace);
        } finally {
            ReflectionTestUtils.setField(runs, STRATEGY, PlanningStrategyType.DETERMINISTIC);
            ReflectionTestUtils.setField(runs, PROVIDER, old);
        }
        return run;
    }

    private void verifyOverlap(String name) {
        if (name.equals("E15")) {
            assertThat(W11Oracle.check(input, List.of(new Row(1, 1, 480, 510, false, false),
                    new Row(2, 1, 495, 525, false, false)), List.of(60)).broken()).contains(7);
        }
    }

    private static void safe(String value) {
        assertThat(value).doesNotContain("W11PRIVATE", "linh-E", "fixture-key", "Essay ", "Seminar ",
                "\"ownerId\"", "\"taskId\"", "\"userId\"", "\"fullName\"");
    }

    private static String reply(String name, int call) throws HttpTimeoutException {
        if (name.endsWith("timeout")) {
            throw new HttpTimeoutException(MARKER);
        }
        if (name.equals("E16")) {
            return OVERLAP;
        }
        if (call > 1) {
            return VALID;
        }
        return switch (name) {
            case "E14-id" -> VALID.replace("t1", "t99");
            case "E14-json" -> "{";
            case "E15" -> OVERLAP;
            default -> VALID;
        };
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void nativeRescue(org.springframework.boot.test.system.CapturedOutput log) throws Exception {
        String name = "E29-native";
        setup(name, 60);
        tasks.patch(user, task, version(), TITLE, Map.of(TITLE, MARKER));
        var requests = new CopyOnWriteArrayList<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                boolean first = requests.size() == 1;
                var function = Map.of("name", first ? "validate_plan" : "apply_plan",
                        "arguments", first ? VALID : "{}");
                var call = Map.of("id", "turn-" + requests.size(), "type", "function", "function", function);
                var message = Map.of("role", "assistant", "content", "", "tool_calls", List.of(call));
                byte[] response = JSON.writeValueAsBytes(Map.of("object", "chat.completion", "id", "fixture",
                        "created", 0, "model", "offline", "choices", List.of(Map.of("index", 0,
                                "finish_reason", "tool_calls", "message", message)),
                        "usage", Map.of("prompt_tokens", 8, "completion_tokens", 3, "total_tokens", 11)));
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        var provider = new PlanningProvider("openai", "http://127.0.0.1:" + server.getAddress().getPort()
                + "/v1", "offline", "fixture-key");
        var directory = Path.of(System.getenv("W11_DIR"), name);
        long run;
        try {
            run = scripted(name, directory, provider, PlanningStrategyType.SINGLE_AGENT);
        } finally {
            server.stop(0);
        }
        assertThat(requests).hasSize(2);
        requests.forEach(W11Phase2FaultTest::safe);
        assertThat(requests.getLast()).contains("candidateRef", "validate_plan").doesNotContain("apply_plan");
        var result = draft(name, run, input, 60);
        assertThat(active()).isNull();
        var terminal = JSON.readTree(jdbc.queryForObject(TERMINAL, String.class, run));
        assertThat(terminal.path("outcome").asString()).isEqualTo("PARTIAL");
        assertThat(terminal.path("verifiedCandidates").asInt()).isOne();
        assertThat(terminal.path("toolCalls").asInt()).isOne();
        assertThat(terminal.path("modelCalls").asInt()).isEqualTo(2);
        assertThat(terminal.path("provenance").asString()).isEqualTo("AI");
        try (var files = Files.list(directory)) {
            var traces = files.filter(p -> p.toString().endsWith(".jsonl")).toList();
            assertThat(traces).hasSize(1);
            String events = Files.readString(traces.getFirst());
            safe(events);
            assertThat(events).contains("tool_rejected", "PROTOCOL_ERROR").doesNotContain("apply_plan");
        }
        safe(log.getAll());
        safe(Files.readString(save(name + "-export.json", List.of(terminal, requests.size(), result,
                "payload/history/log/trace scanned"))));
    }

    @Test
    void e15PublicationVeto() throws Exception {
        setup("E15-veto", 60);
        long run = enqueue(GENERATE, "veto", 202).path(RUN_ID).asLong();
        var claim = worker.claim();
        var capture = worker.capture(claim);
        var invalid = List.of(new Row(1, 1, 480, 510, false, false), new Row(2, 1, 495, 525, false, false));
        var verdict = W11Oracle.check(input, invalid, List.of(60));
        assertThat(verdict.broken()).contains(7);
        var allocations = invalid.stream().map(row -> new Allocation(row.id(), task,
                        WEEK.atStartOfDay().plusMinutes(row.start()),
                        WEEK.atStartOfDay().plusMinutes(row.end()), false, false)).toList();
        // Simulate an upstream ACCEPT reaching the final writer even though workflow normally vetoes earlier.
        worker.publish(claim, capture, new PlanningProvider.Result(allocations, "AI"));
        assertThat(read(run, "STALE").path("errorCode").asString()).isEqualTo("PLAN_INVALID");
        assertThat(count(REVISIONS)).isZero();
        save("E15-veto.json", List.of(run, invalid, verdict, "PLAN_INVALID"));
    }

    @Test
    void e20() throws Exception {
        setup("E20", 60);
        var expected = draft("E20", generate(GENERATE, "same"), input, 60);
        String match = version();
        var gate = new java.util.concurrent.CyclicBarrier(2);
        java.util.concurrent.Callable<JsonNode> request = () -> {
            gate.await(10, java.util.concurrent.TimeUnit.SECONDS);
            return http(user, command(path(revision) + APPLY, "same", match, ""), 200);
        };
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = pool.submit(request);
            var second = pool.submit(request);
            assertThat(first.get(15, java.util.concurrent.TimeUnit.SECONDS))
                    .isEqualTo(second.get(15, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertThat(active()).isEqualTo(revision);
        assertThat(rows(active())).isEqualTo(expected);
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where owner_id=? and state='ACTIVE'",
                Integer.class, user)).isOne();
    }

    @ParameterizedTest
    @ValueSource(ints = {54999, 55000, 55001, 59999, 60000, 60001})
    void cutoff(int millis) throws Exception {
        String name = "edge-" + millis;
        setup(name, 60);
        long run = enqueue(GENERATE, name, 202).path(RUN_ID).asLong();
        var claim = worker.claim();
        assertThat(claim.id()).isEqualTo(run);
        var capture = worker.capture(claim);
        var context = new com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext(
                claim.policy(), null, clock);
        var candidate = PlanningEngine.generate(capture.inputs().snapshot());
        var proposed = candidate.allocations().stream().map(a -> new Row(a.id(), 1,
                minute(a.start().atZone(ZONE).toInstant()), minute(a.end().atZone(ZONE).toInstant()),
                a.pinned(), a.checkedIn())).toList();
        assertThat(W11Oracle.check(input, proposed, List.of(60)).broken()).isEmpty();
        // For writer probes the candidate is registered before 55s. For compute probes vary registration itself.
        int registration = millis > 55001 ? 54999 : millis;
        when(clock.instant()).thenReturn(at(420).plusMillis(registration));
        boolean accepted = context.registerCandidate(candidate);
        assertThat(accepted).isEqualTo(registration < 55000);
        ReflectionTestUtils.invokeMethod(context, "close");
        when(clock.instant()).thenReturn(at(420).plusMillis(millis));
        var proposal = new PlanningProvider.Result(candidate.allocations(), strategy.provenance());
        if (accepted) {
            worker.publish(claim, capture, proposal);
        } else {
            // Explicit cleanup after registration rejection bypasses the worker lifecycle.
            worker.fail(claim);
        }
        boolean published = accepted && millis < 60000;
        if (published) {
            var stored = draft(name, run, input, 60);
            assertThat(stored).usingRecursiveFieldByFieldElementComparatorIgnoringFields("id")
                    .containsExactlyElementsOf(proposed);
        } else {
            assertThat(count(REVISIONS)).isZero();
        }
        String status = published ? "SUCCEEDED" : "FAILED";
        var before = read(run, status);
        String terminal = jdbc.queryForObject(TERMINAL, String.class, run);
        if (millis >= 60000) {
            assertThat(before.path("errorCode").asString()).isEqualTo("DEADLINE_EXCEEDED");
            assertThat(JSON.readTree(terminal).path("termination").asString()).isEqualTo("DEADLINE_EXCEEDED");
        }
        when(clock.instant()).thenReturn(at(420).plusSeconds(62));
        worker.publish(claim, capture, proposal);
        var after = read(run, status);
        assertThat(after.path("errorCode")).isEqualTo(before.path("errorCode"));
        assertThat(after.path(REVISION_ID)).isEqualTo(before.path(REVISION_ID));
        assertThat(jdbc.queryForObject(TERMINAL, String.class, run)).isNotNull().isEqualTo(terminal);
        assertThat(count(REVISIONS)).isEqualTo(published ? 1 : 0);
        save(name + "-terminal.json", List.of(run, registration, millis, accepted, JSON.readTree(terminal)));
    }
}
