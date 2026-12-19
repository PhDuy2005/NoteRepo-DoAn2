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
    private static final String REVIEW_ACCEPT = "{\"verdict\":\"ACCEPT\",\"issues\":[]}";
    private static final String PROFILE_ROLE = "PROFILE";
    private static final String PLANNING_ROLE = "PLANNING";
    private static final String PROFILE_ORDER = "{\"order\":[\"t1\"]}";
    private static final String VALID_PLAN = "{\"allocations\":[{\"task\":\"t1\",\"start\":300,\"end\":360}]}";

    @Test
    void profileUsesDeadlineImportanceAndStableIdOrdering() {
        var week = LocalDate.of(2026, 12, 14);
        var early = week.plusDays(1).atStartOfDay();
        var late = week.plusDays(2).atStartOfDay();
        var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneId.of("UTC"),
                "v1", 180, 60, "ANY", List.of(),
                List.of(new PlanningSnapshot.TaskDemand(40, 1, late, 5, 0, 0),
                        new PlanningSnapshot.TaskDemand(30, 1, early, 1, 0, 0),
                        new PlanningSnapshot.TaskDemand(20, 1, early, 5, 0, 0),
                        new PlanningSnapshot.TaskDemand(10, 1, early, 5, 0, 0)), List.of());
        var calls = new ArrayList<String>();
        var inputs = new ArrayList<String>();
        var profiles = new java.util.concurrent.atomic.AtomicInteger();
        var provider = new PlanningProvider((role, input, deadline) -> {
            calls.add(role);
            inputs.add(input);
            return switch (role) {
                case PROFILE_ROLE -> profiles.getAndIncrement() == 0
                        ? "{\"order\":[\"t1\",\"t2\",\"t3\",\"t4\"]}"
                        : "{\"order\":[\"t4\",\"t3\",\"t2\",\"t1\"]}";
                case PLANNING_ROLE -> "{\"allocations\":[]}";
                default -> REVIEW_ACCEPT;
            };
        });
        assertEquals("AI", provider.generate(snapshot, Instant.now().plusSeconds(5)).provenance());
        assertEquals(List.of(PROFILE_ROLE, PROFILE_ROLE, PLANNING_ROLE, "REVIEW"), calls);
        org.assertj.core.api.Assertions.assertThat(inputs.getFirst())
                .contains("\"requiredOrder\":[\"t4\",\"t3\",\"t2\",\"t1\"]");
    }

    @Test
    void reviewRevisionSuppliesOnlyBoundedOpinionToRetry() {
        var reviewCalls = new java.util.concurrent.atomic.AtomicInteger();
        var inputs = new ArrayList<String>();
        var provider = new PlanningProvider((role, input, deadline) -> {
            inputs.add(input);
            return switch (role) {
                case PROFILE_ROLE -> PROFILE_ORDER;
                case PLANNING_ROLE -> VALID_PLAN;
                default -> reviewCalls.getAndIncrement() == 0
                        ? "{\"verdict\":\"REVISE\",\"issues\":[{\"code\":\"DEADLINE\","
                                + "\"suggestionCode\":\"RECHECK\"}]}"
                        : REVIEW_ACCEPT;
            };
        });
        assertEquals("AI", provider.generate(snapshot(), Instant.now().plusSeconds(5)).provenance());
        assertEquals(2, reviewCalls.get());
        org.assertj.core.api.Assertions.assertThat(inputs.get(3))
                .contains("AI review opinion: revisit DEADLINE:RECHECK.");
    }

    @Test
    void deterministicFailureSkipsReviewAndRepairsWithRuleCode() {
        var calls = new ArrayList<String>();
        var inputs = new ArrayList<String>();
        var plans = new java.util.concurrent.atomic.AtomicInteger();
        var provider = new PlanningProvider((role, input, deadline) -> {
            calls.add(role);
            inputs.add(input);
            return switch (role) {
                case PROFILE_ROLE -> PROFILE_ORDER;
                case PLANNING_ROLE -> plans.getAndIncrement() == 0
                        ? "{\"allocations\":[{\"task\":\"t1\",\"start\":300,\"end\":301}]}"
                        : VALID_PLAN;
                default -> REVIEW_ACCEPT;
            };
        });
        assertEquals("AI", provider.generate(snapshot(), Instant.now().plusSeconds(5)).provenance());
        assertEquals(List.of(PROFILE_ROLE, PLANNING_ROLE, PROFILE_ROLE, PLANNING_ROLE, "REVIEW"), calls);
        org.assertj.core.api.Assertions.assertThat(inputs.get(2)).contains("DURATION_OR_ALIGNMENT");
    }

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
                                case PROFILE_ROLE -> PROFILE_ORDER;
                                case PLANNING_ROLE ->
                                        VALID_PLAN;
                                default -> REVIEW_ACCEPT;
                            };
                        });
        var result = provider.generate(snapshot(), Instant.now().plusSeconds(5));
        assertEquals("AI", result.provenance());
        assertEquals(List.of(PROFILE_ROLE, PLANNING_ROLE, "REVIEW"), calls);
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
                                    role.equals(PROFILE_ROLE) ? PROFILE_ORDER : plan);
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
                                    case 0 -> PROFILE_ORDER;
                                    case 1 ->
                                            VALID_PLAN;
                                    default -> REVIEW_ACCEPT;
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
                                case PROFILE_ROLE -> PROFILE_ORDER;
                                case PLANNING_ROLE ->
                                        VALID_PLAN;
                                default -> REVIEW_ACCEPT;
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
