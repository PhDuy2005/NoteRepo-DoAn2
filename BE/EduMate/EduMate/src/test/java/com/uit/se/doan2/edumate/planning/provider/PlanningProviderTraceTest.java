package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

class PlanningProviderTraceTest {
    private static final String REVIEW_ACCEPT = "{\"verdict\":\"ACCEPT\",\"issues\":[]}";
    @Test
    void cutoffFailureSkipsReviewAndRepairsWithRoundedCutoff(
            @org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        var recorder = new TraceRecorder(true, dir.toString(), Duration.ofDays(1));
        var roles = new ArrayList<String>();
        var inputs = new ArrayList<String>();
        var planningCalls = new AtomicInteger();
        var provider = new PlanningProvider((role, input, deadline) -> {
            roles.add(role);
            inputs.add(input);
            return switch (role) {
                case "PROFILE" -> "{\"order\":[\"t1\"]}";
                case "PLANNING" -> planningCalls.getAndIncrement() == 0
                        ? "{\"allocations\":[{\"task\":\"t1\",\"start\":600,\"end\":660}]}"
                        : "{\"allocations\":[{\"task\":\"t1\",\"start\":601,\"end\":661}]}";
                default -> REVIEW_ACCEPT;
            };
        });
        provider.setTraceRecorder(recorder);
        var context = provider.startTrace();
        var week = LocalDate.of(2026, 12, 14);
        var snapshot = new PlanningSnapshot(1, week, week.atTime(10, 0, 30), ZoneOffset.UTC,
                "v1", 180, 60, "MORNING", List.of(),
                List.of(new PlanningSnapshot.TaskDemand(10, 1, week.plusDays(1).atStartOfDay(), 1, 60, 0)),
                List.of(new PlanningSnapshot.Allocation(20, 10, week.atTime(8, 0), week.atTime(9, 0),
                        true, true)));

        var result = provider.generate(snapshot, Instant.now().plusSeconds(5), context);

        assertThat(result.provenance()).isEqualTo("AI");
        assertThat(roles).containsExactly("PROFILE", "PLANNING", "PROFILE", "PLANNING", "REVIEW");
        assertThat(inputs.getFirst()).contains("\"cutoff\":601");
        assertThat(inputs.get(2))
                .contains("Previous attempt violated TIME/CUTOFF: candidate start=600; minimum cutoff=601.");
        var events = Files.readAllLines(dir.resolve(context.id() + ".jsonl"));
        assertThat(events).hasSize(2);
        assertThat(events.getFirst()).contains("\"attempt\":1", "\"code\":\"CUTOFF\"",
                "rejected_by_validator");
        assertThat(events.get(1)).contains("\"attempt\":2", "accepted_by_validator");
    }

    @Test
    void rejectedCandidateEmitsRealVerifierFailure(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        var recorder = new TraceRecorder(true, dir.toString(), Duration.ofDays(1));
        var provider = new PlanningProvider((role, input, deadline) -> switch (role) {
            case "PROFILE" -> "{\"order\":[\"t1\"]}";
            case "PLANNING" -> "{\"allocations\":[{\"task\":\"t1\",\"start\":600,\"end\":601}]}";
            default -> REVIEW_ACCEPT;
        });
        provider.setTraceRecorder(recorder);
        var context = provider.startTrace();
        var week = LocalDate.of(2026, 12, 14);
        var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
                "v1", 180, 60, "MORNING", List.of(),
                List.of(new PlanningSnapshot.TaskDemand(10, 1, week.plusDays(1).atStartOfDay(), 1, 60, 0)),
                List.of());
        provider.generate(snapshot, Instant.now().plusSeconds(5), context);
        var lines = Files.readAllLines(dir.resolve(context.id() + ".jsonl"));
        assertThat(lines.stream().anyMatch(line -> line.contains("\"type\":\"verifier\"")
                && line.contains("\"status\":\"failed\"")
                && line.contains("rejected_by_validator") && line.contains("DURATION_OR_ALIGNMENT")
                && line.contains("\"seen\":null") && line.contains("\"expected\":null"))).isTrue();
    }

    @Test
    void realHttpCallsAndValidatorProduceSanitizedTrace() throws Exception {
        Path dir = Path.of("build", "trace-evidence").toAbsolutePath();
        var recorder = new TraceRecorder(true, dir.toString(), Duration.ofDays(1));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var count = new AtomicInteger();
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            String content = switch (count.getAndIncrement()) {
                case 0 -> "{\"order\":[\"bad\"]}";
                case 1 -> "{\"order\":[]}";
                case 2 -> "{\"allocations\":[]}";
                default -> REVIEW_ACCEPT;
            };
            String body = "{\"id\":\"test\",\"object\":\"chat.completion\",\"created\":1,"
                    + "\"model\":\"test-model\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\","
                    + "\"content\":" + new ObjectMapper().writeValueAsString(content)
                    + "},\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":5,"
                    + "\"completion_tokens\":3,\"total_tokens\":8}}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        try {
            var provider = new PlanningProvider("openai",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "test-model", "fixture-key");
            provider.setTraceRecorder(recorder);
            var context = provider.startTrace();
            var week = LocalDate.of(2026, 12, 14);
            var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
                    "v1", 180, 60, "MORNING", List.of(), List.of(), List.of());
            assertThat(provider.generate(snapshot, Instant.now().plusSeconds(20), context).provenance())
                    .isEqualTo("AI");
            var lines = Files.readAllLines(dir.resolve(context.id() + ".jsonl"));
            assertThat(lines).hasSize(5);
            var mapper = new ObjectMapper();
            var events = lines.stream().map(mapper::readTree).toList();
            assertThat(events.stream().map(node -> node.get("seq").asInt()).toList())
                    .containsExactly(1, 2, 3, 4, 5);
            assertThat(events.get(0).get("role").asString()).isEqualTo("profile");
            assertThat(events.get(1).get("role").asString()).isEqualTo("profile");
            assertThat(events.get(2).get("role").asString()).isEqualTo("planning");
            assertThat(events.get(3).get("type").asString()).isEqualTo("verifier");
            assertThat(events.get(4).get("role").asString()).isEqualTo("review");
            assertThat(events.get(0).get("attempt").asInt()).isEqualTo(1);
            assertThat(events.get(1).get("attempt").asInt()).isEqualTo(2);
            assertThat(lines.get(3)).contains("verifier", "accepted_by_validator");
            assertThat(String.join("", lines)).doesNotContain("fixture-key", "allocations", "order");
        } finally {
            server.stop(0);
        }
    }
}
