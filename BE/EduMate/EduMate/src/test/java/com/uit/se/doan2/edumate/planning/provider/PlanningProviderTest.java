package com.uit.se.doan2.edumate.planning.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;

class PlanningProviderTest {
    private static final String PROFILE_ROLE = "PROFILE";

    private PlanningSnapshot snapshot() {
        return new PlanningSnapshot(
                77,
                LocalDate.of(2026, 12, 14),
                LocalDateTime.of(2026, 12, 14, 0, 0),
                ZoneId.of("UTC"),
                "v1",
                180,
                60,
                "MORNING",
                List.of(),
                List.of(
                        new PlanningSnapshot.TaskDemand(
                                987654, 77, LocalDateTime.of(2026, 12, 15, 0, 0), 1, 60, 0)),
                List.of());
    }

    @Test
    void validThreeRolesAndSafeInput() {
        List<String> calls = new ArrayList<>();
        var provider =
                new PlanningProvider(
                        (role, input, deadline) -> {
                            calls.add(role);
                            assertFalse(input.contains("987654"));
                            assertFalse(input.contains("77"));
                            return switch (role) {
                                case PROFILE_ROLE -> "{\"order\":[\"t1\"]}";
                                case "PLANNING" ->
                                        "{\"allocations\":[{\"task\":\"t1\",\"start\":300,\"end\":360}]}";
                                default -> "{\"approved\":true}";
                            };
                        });
        var result = provider.generate(snapshot(), Instant.now().plusSeconds(5));
        assertEquals("AI", result.provenance());
        assertEquals(List.of(PROFILE_ROLE, "PLANNING", "REVIEW"), calls);
        assertEquals(987654, result.allocations().getFirst().taskId());
    }

    @Test
    void invalidSchemasUnknownReferencesAndTimeoutFallback() {
        for (String plan :
                List.of(
                        "{\"allocations\":[],\"extra\":1}",
                        "{\"allocations\":[{\"task\":\"t9\",\"start\":300,\"end\":360}]}",
                        "{\"allocations\":[{\"task\":\"t1\",\"start\":300,\"end\":360},"
                        + "{\"task\":\"t1\",\"start\":300,\"end\":360}]}")) {
            var provider =
                    new PlanningProvider(
                            (role, input, deadline) ->
                                    role.equals(PROFILE_ROLE) ? "{\"order\":[\"t1\"]}" : plan);
            assertEquals(
                    "RULE_BASED",
                    provider.generate(snapshot(), Instant.now().plusSeconds(5)).provenance());
        }
        var timeout =
                new PlanningProvider(
                        (role, input, deadline) -> {
                            throw new java.net.http.HttpTimeoutException("timeout");
                        });
        assertEquals(
                "RULE_BASED",
                timeout.generate(snapshot(), Instant.now().plusSeconds(5)).provenance());
    }

    @Test
    void httpAdaptersCallThreeRoles() throws Exception {
        for (String providerName : List.of("openai", "ollama")) {
            var server =
                    com.sun.net.httpserver.HttpServer.create(
                            new java.net.InetSocketAddress("127.0.0.1", 0), 0);
            var count = new java.util.concurrent.atomic.AtomicInteger();
            server.createContext(
                    "/v1/chat/completions",
                    exchange -> {
                        int role = count.getAndIncrement();
                        String content =
                                switch (role) {
                                    case 0 -> "{\"order\":[\"t1\"]}";
                                    case 1 ->
                                            "{\"allocations\":[{\"task\":\"t1\",\"start\":300,\"end\":360}]}";
                                    default -> "{\"approved\":true}";
                                };
                        var mapper = new tools.jackson.databind.ObjectMapper();
                        Object body =
                                Map.of(
                                        "id",
                                        "test",
                                        "object",
                                        "chat.completion",
                                        "created",
                                        1,
                                        "model",
                                        "example",
                                        "choices",
                                        List.of(
                                                Map.of(
                                                        "index",
                                                        0,
                                                        "finish_reason",
                                                        "stop",
                                                        "message",
                                                        Map.of(
                                                                "role",
                                                                "assistant",
                                                                "content",
                                                                content))));
                        byte[] bytes = mapper.writeValueAsBytes(body);
                        exchange.sendResponseHeaders(200, bytes.length);
                        exchange.getResponseBody().write(bytes);
                        exchange.close();
                    });
            server.start();
            try {
                var provider =
                        new PlanningProvider(
                                providerName,
                                "http://127.0.0.1:"
                                        + server.getAddress().getPort()
                                        + (providerName.equals("ollama") ? "" : "/v1"),
                                "example",
                                "");
                assertEquals(
                        "AI",
                        provider.generate(snapshot(), Instant.now().plusSeconds(10)).provenance());
                assertEquals(3, count.get());
            } finally {
                server.stop(0);
            }
        }
    }

    @Test
    void realProviderSpikeWhenConfigured() {
        String url = System.getenv("W6_SPIKE_URL");
        org.junit.jupiter.api.Assumptions.assumeTrue(url != null && !url.isBlank());
        var provider =
                new PlanningProvider(
                        System.getenv().getOrDefault("W6_SPIKE_PROVIDER", "openai"),
                        url,
                        System.getenv("W6_SPIKE_MODEL"),
                        System.getenv().getOrDefault("W6_SPIKE_KEY", ""));
        var result = provider.generate(snapshot(), Instant.now().plusSeconds(90));
        assertEquals(
                "AI",
                result.provenance(),
                "Actual model must complete all roles and pass W5 validation");
    }

    @Test
    void duplicateJsonKeysAndRepairAreBounded() {
        var count = new java.util.concurrent.atomic.AtomicInteger();
        var malformed =
                new PlanningProvider(
                        (role, input, deadline) -> {
                            count.incrementAndGet();
                            return "{\"order\":[\"t1\"],\"order\":[\"t1\"]}";
                        });
        assertEquals(
                "RULE_BASED",
                malformed.generate(snapshot(), Instant.now().plusSeconds(5)).provenance());
        assertEquals(4, count.get());
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        var repaired =
                new PlanningProvider(
                        (role, input, deadline) -> {
                            if (role.equals(PROFILE_ROLE) && attempts.getAndIncrement() == 0) {
                                return "{}";
                            }
                            return switch (role) {
                                case PROFILE_ROLE -> "{\"order\":[\"t1\"]}";
                                case "PLANNING" ->
                                        "{\"allocations\":[{\"task\":\"t1\",\"start\":300,\"end\":360}]}";
                                default -> "{\"approved\":true}";
                            };
                        });
        assertEquals(
                "AI", repaired.generate(snapshot(), Instant.now().plusSeconds(5)).provenance());
        assertEquals(2, attempts.get());
    }

    @Test
    void expiredDeadlineNeverCallsProvider() {
        var provider =
                new PlanningProvider(
                        (role, input, deadline) -> {
                            fail("expired request made");
                            return "";
                        });
        assertEquals(
                "RULE_BASED",
                provider.generate(snapshot(), Instant.now().minusSeconds(1)).provenance());
    }
}
