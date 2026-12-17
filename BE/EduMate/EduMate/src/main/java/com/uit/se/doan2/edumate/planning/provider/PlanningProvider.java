package com.uit.se.doan2.edumate.planning.provider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;

@Service
public class PlanningProvider {
    private static final String PROVIDER_OLLAMA = "ollama";
    private static final String FIELD_START = "start";
    private static final String FIELD_END = "end";

    public static final String PROMPT_VERSION = "w6-v1";

    public static String promptHash() {
        try {
            String template =
                    instruction("PROFILE")
                            + "\n"
                            + instruction("PLANNING")
                            + "\n"
                            + instruction("REVIEW")
                            + "\n"
                            + "Previous attempt was invalid. Follow the schema and constraints"
                            + " exactly.";
            byte[] hash =
                    java.security.MessageDigest.getInstance("SHA-256")
                            .digest(template.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public record Result(
            List<Allocation> allocations, String provenance, String model, String fallbackReason) {
        public Result(List<Allocation> allocations, String provenance) {
            this(
                    allocations,
                    provenance,
                    "unknown",
                    "RULE_BASED".equals(provenance) ? "UNSPECIFIED" : "NONE");
        }
    }

    @FunctionalInterface
    public interface Transport {
        String call(String role, String input, Instant deadline) throws Exception;
    }

    private final ObjectMapper mapper =
            tools.jackson.databind.json.JsonMapper.builder(
                            tools.jackson.core.json.JsonFactory.builder()
                                    .enable(
                                            tools.jackson.core.StreamReadFeature
                                                    .STRICT_DUPLICATE_DETECTION)
                                    .build())
                    .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .build();
    private final Transport transport;
    private final int maxRepairs;
    private final String modelName;

    public PlanningProvider(
            @Value("${edumate.planning.provider:${PLANNING_PROVIDER:disabled}}") String provider,
            @Value("${edumate.planning.endpoint:${OPENAI_BASE_URL:}}") String endpoint,
            @Value("${edumate.planning.model:${OPENAI_MODEL:}}") String model,
            @Value("${edumate.planning.api-key:${OPENAI_API_KEY:}}") String key) {
        this(provider, endpoint, model, key, "", "", 3);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public PlanningProvider(
            @Value("${edumate.planning.provider:${PLANNING_PROVIDER:disabled}}") String provider,
            @Value("${edumate.planning.endpoint:${OPENAI_BASE_URL:}}") String endpoint,
            @Value("${edumate.planning.model:${OPENAI_MODEL:}}") String model,
            @Value("${edumate.planning.api-key:${OPENAI_API_KEY:}}") String key,
            @Value("${OLLAMA_BASE_URL:}") String ollamaEndpoint,
            @Value("${OLLAMA_MODEL:}") String ollamaModel,
            @Value("${edumate.planning.max-repairs:${PLANNING_MAX_REPAIRS:3}}") int maxRepairs) {
        this.transport =
                (role, input, deadline) ->
                        request(
                                provider,
                                provider.equals(PROVIDER_OLLAMA) && !ollamaEndpoint.isBlank()
                                        ? ollamaEndpoint
                                        : endpoint,
                                provider.equals(PROVIDER_OLLAMA) && !ollamaModel.isBlank()
                                        ? ollamaModel
                                        : model,
                                provider.equals(PROVIDER_OLLAMA) ? "" : key,
                                role,
                                input,
                                deadline);
        this.maxRepairs = Math.max(0, Math.min(3, maxRepairs));
        this.modelName = provider.equals(PROVIDER_OLLAMA) && !ollamaModel.isBlank() ? ollamaModel : model;
    }

    public PlanningProvider(Transport transport) {
        this.transport = transport;
        this.maxRepairs = 3;
        this.modelName = "test-transport";
    }

    public String modelName() {
        return modelName;
    }

    public Result generate(PlanningSnapshot snapshot, Instant deadline) {
        for (int attempt = 0;
                attempt <= maxRepairs && Instant.now().isBefore(deadline);
                attempt++) {
            String[] stage = {"INPUT"};
            long started = System.nanoTime();
            try {
                return attempt(snapshot, deadline, attempt, stage);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception failure) {
                java.util.logging.Logger.getLogger(PlanningProvider.class.getName())
                        .info(
                                "planning provider attempt="
                                        + attempt
                                        + " stage="
                                        + stage[0]
                                        + " failure="
                                        + failure.getClass().getSimpleName()
                                        + " elapsedMs="
                                        + (System.nanoTime() - started) / 1000000);
            }
        }
        return new Result(
                PlanningEngine.generate(snapshot).allocations(),
                "RULE_BASED",
                modelName,
                "PROVIDER_UNAVAILABLE_OR_INVALID");
    }

    private Result attempt(PlanningSnapshot snapshot, Instant deadline, int attempt, String[] stage)
            throws Exception {

        validateSnapshot(snapshot);
        LocalDateTime origin = snapshot.weekStart().atStartOfDay();
        Map<String, Long> aliases = new HashMap<>();
        String input = buildInput(snapshot, origin, aliases);
        if (attempt > 0) {
            input += "\nPrevious attempt was invalid. Follow the schema and constraints exactly.";
        }
        stage[0] = "PROFILE";
        JsonNode profile = parse(call("PROFILE", input, deadline));
        PlanningProviderRows.exact(profile, Set.of("order"));
        JsonNode order = profile.get("order");
        validateOrder(order, aliases);
        stage[0] = "PLANNING";
        JsonNode plan = parse(call("PLANNING", input + "\nPROFILE:" + profile, deadline));
        PlanningProviderRows.exact(plan, Set.of("allocations"));
        JsonNode rows = plan.get("allocations");
        if (!rows.isArray() || rows.size() > 512) {
            throw new IllegalArgumentException();
        }
        List<Allocation> allocations = PlanningProviderRows.parse(snapshot, origin, aliases, rows);
        stage[0] = "REVIEW";
        JsonNode review =
                parse(call("REVIEW", input + "\nPROFILE:" + profile + "\nPLAN:" + plan, deadline));
        PlanningProviderRows.exact(review, Set.of("approved"));
        if (!approved(review, deadline)) {
            throw new IllegalArgumentException();
        }
        stage[0] = "VALIDATION";
        var validated = PlanningEngine.validate(snapshot, allocations);
        if (validated.valid()) {
            return new Result(validated.allocations(), "AI", modelName, "NONE");
        }
        java.util.logging.Logger.getLogger(PlanningProvider.class.getName())
                .info(
                        "planning validation codes="
                                + validated.violations().stream()
                                        .map(PlanningEngine.Finding::code)
                                        .distinct()
                                        .sorted()
                                        .toList());
        throw new IllegalArgumentException();
    }

    private String buildInput(PlanningSnapshot snapshot, LocalDateTime origin,
            Map<String, Long> aliases) {
        List<Map<String, Object>> tasks = new ArrayList<>();
        for (var task : snapshot.tasks()) {
            if (task.ownerId() != snapshot.ownerId()) {
                continue;
            }
            String alias = "t" + (aliases.size() + 1);
            aliases.put(alias, task.id());
            tasks.add(
                    Map.of(
                            "task",
                            alias,
                            "deadline",
                            minute(origin, task.deadline()),
                            "importance",
                            task.importance(),
                            "remaining",
                            task.remainingMinutes(),
                            "reserved",
                            task.reservedOtherWeeksMinutes()));
        }
        List<Map<String, Object>> busy = new ArrayList<>();
        for (var interval : snapshot.unavailable()) {
            busy.add(
                    Map.of(
                            FIELD_START,
                            minute(origin, interval.start()),
                            FIELD_END,
                            minute(origin, interval.end())));
        }
        for (var allocation : snapshot.protectedAllocations()) {
            busy.add(
                    Map.of(
                            FIELD_START,
                            minute(origin, allocation.start()),
                            FIELD_END,
                            minute(origin, allocation.end())));
        }
        return
                mapper.writeValueAsString(
                        Map.of(
                                "tasks",
                                tasks,
                                "busy",
                                busy,
                                "cutoff",
                                minute(origin, snapshot.cutoff()),
                                "dailyCap",
                                snapshot.dailyCapMinutes(),
                                "preferredDuration",
                                snapshot.preferredDurationMinutes(),
                                "preferredPeriod",
                                Set.of("MORNING", "AFTERNOON", "EVENING")
                                                .contains(snapshot.preferredPeriod())
                                        ? snapshot.preferredPeriod()
                                        : "ANY"));
    }

    private static boolean approved(JsonNode review, Instant deadline) {
        return review.get("approved").isBoolean() && review.get("approved").asBoolean()
                && Instant.now().isBefore(deadline);
    }

    private static void validateSnapshot(PlanningSnapshot snapshot) {
        if (snapshot.tasks().size() > 512
                || snapshot.unavailable().size() > 1024
                || snapshot.protectedAllocations().size() > 512) {
            throw new IllegalArgumentException();
        }
    }

    private static void validateOrder(JsonNode order, Map<String, Long> aliases) {
        if (!order.isArray() || order.size() != aliases.size()) {
            throw new IllegalArgumentException();
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode item : order) {
            if (!item.isTextual()
                    || !aliases.containsKey(item.asString())
                    || !seen.add(item.asString())) {
                throw new IllegalArgumentException();
            }
        }
    }

    private String call(String role, String input, Instant deadline) throws Exception {
        if (!Instant.now().isBefore(deadline)) {
            throw new IllegalStateException();
        }
        String response = transport.call(role, input, deadline);
        if (!Instant.now().isBefore(deadline)) {
            throw new IllegalStateException();
        }
        return response;
    }

    private static long minute(LocalDateTime base, LocalDateTime value) {
        return Duration.between(base, value).toMinutes();
    }

    private JsonNode parse(String value) {
        if (value == null || value.length() > 65536) {
            throw new IllegalArgumentException();
        }
        return mapper.readTree(value);
    }


    private String request(
            String provider,
            String endpoint,
            String model,
            String key,
            String role,
            String input,
            Instant deadline)
            throws Exception {
        if (!validProvider(provider, endpoint, model)) {
            throw new IllegalStateException();
        }
        endpoint = resolveEndpoint(provider, endpoint);
        Duration remaining = Duration.between(Instant.now(), deadline);
        if (remaining.isNegative() || remaining.isZero()) {
            throw new IllegalStateException();
        }
        String instruction = instruction(role);
        var options =
                org.springframework.ai.openai.OpenAiChatOptions.builder()
                        .baseUrl(endpoint)
                        .apiKey(key.isBlank() ? "unused" : key)
                        .model(model)
                        .maxRetries(0)
                        .timeout(remaining)
                        .build();
        var chat = org.springframework.ai.openai.OpenAiChatModel.builder().options(options).build();
        return chat.call(instruction + "\n" + input);
    }

    private static boolean validProvider(String provider, String endpoint, String model) {
        return (provider.equals("openai") || provider.equals(PROVIDER_OLLAMA))
                && !endpoint.isBlank() && !model.isBlank();
    }

    private static String resolveEndpoint(String provider, String endpoint) {
        if (provider.equals(PROVIDER_OLLAMA)) {
            var uri = java.net.URI.create(endpoint);
            if (uri.getPath() == null || uri.getPath().isEmpty() || uri.getPath().equals("/")) {
                endpoint = endpoint.replaceAll("/+$", "") + "/v1";
            }
        }
        return endpoint;
    }

    private static String instruction(String role) {
        return switch (role) {
            case "PROFILE" ->
                    "Return JSON only: {\"order\":[task aliases in priority order]}."
                            + " Include every task exactly once.";
            case "PLANNING" ->
                    "Return JSON only:"
                        + " {\"allocations\":[{\"task\":alias,\"start\":minute,\"end\":minute}]}."
                        + " Honor deadlines, busy periods, daily cap, demand, 15 minute breaks and"
                        + " 30-180 minute durations.";
            case "REVIEW" -> "Review this plan and return JSON only: {\"approved\":true or false}.";
            default -> throw new IllegalArgumentException();
        };
    }
}
