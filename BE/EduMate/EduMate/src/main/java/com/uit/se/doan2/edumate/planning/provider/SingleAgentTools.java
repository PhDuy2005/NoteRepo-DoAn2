package com.uit.se.doan2.edumate.planning.provider;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningAgentFacts;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

/** Per-claim capabilities. Tool handlers see only an immutable snapshot and the verification pool. */
final class SingleAgentTools {
    static final JsonMapper JSON = JsonMapper.builder(JsonFactory.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(32).build()).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private static final String EMPTY = "{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}";
    private static final String CODE = "code";
    private static final String INVALID_ARGUMENTS = "INVALID_ARGUMENTS";
    private static final String CANDIDATE_REF = "candidateRef";
    private static final String RESULT_LIMIT = "RESULT_LIMIT";
    private static final String COMPUTE_DEADLINE = "COMPUTE_DEADLINE";

    enum Tool {
        DEMAND("read_demand", "Read the ordered task demand, deadlines, and existing minutes by alias.", EMPTY),
        CAPACITY("read_capacity", "Read free intervals and upper bounds for additional minutes per day.", EMPTY),
        BASELINE("read_baseline", "Read verified deterministic allocation minutes by task alias.", EMPTY),
        VALIDATE("validate_plan", "Verify the proposed new allocations and obtain a candidate reference.", """
                {"type":"object","properties":{"allocations":{"type":"array","maxItems":336,"items":{
                "type":"object","properties":{"task":{"type":"string"},"start":{"type":"integer","minimum":0,
                "maximum":10079},"end":{"type":"integer","minimum":1,"maximum":10080}},
                "required":["task","start","end"],"additionalProperties":false}}},
                "required":["allocations"],"additionalProperties":false}
                """),
        SUBMIT("submit_plan", "Submit one candidate reference previously returned by validate_plan.", """
                {"type":"object","properties":{"candidateRef":{"type":"string","maxLength":38}},
                "required":["candidateRef"],"additionalProperties":false}
                """);

        private final ToolDefinition definition;

        Tool(String name, String description, String schema) {
            definition = ToolDefinition.builder().name(name).description(description)
                    .inputSchema(JSON.readTree(schema).toString()).build();
        }

        String toolName() {
            return definition.name();
        }

        static Tool recognized(String name) {
            for (Tool tool : values()) {
                if (tool.toolName().equals(name)) {
                    return tool;
                }
            }
            return null;
        }
    }

    private record Reply(String error, Map<String, ?> data) {
        static Reply ok(Map<String, ?> data) {
            return new Reply(null, data);
        }

        static Reply error(String code) {
            return new Reply(code, Map.of(CODE, code));
        }
    }

    private final PlanningSnapshot snapshot;
    private final PlanningExecutionContext context;
    private final LocalDateTime origin;
    private final Map<String, Long> aliases = new HashMap<>();
    private final Map<Long, String> names = new HashMap<>();
    private final List<PlanningAgentFacts.Demand> demands;
    private final Map<Tool, ToolCallback> callbacks = new EnumMap<>(Tool.class);
    private final Map<String, PlanningEngine.Result> candidates = new HashMap<>();
    private final Map<String, List<String>> attempts = new HashMap<>();
    private PlanningEngine.Result baseline;
    private PlanningEngine.Result submitted;
    private int callbacksStarted;
    private String lastError;
    private String lastFingerprint;
    private int grantOrder;

    SingleAgentTools(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        if (snapshot.tasks().size() > 512 || snapshot.unavailable().size() > 1024
                || snapshot.protectedAllocations().size() > 512) {
            throw new IllegalArgumentException("INVALID_SNAPSHOT");
        }
        this.snapshot = snapshot;
        this.context = context;
        origin = snapshot.weekStart().atStartOfDay();
        demands = PlanningAgentFacts.demands(snapshot);
        for (var demand : demands) {
            String alias = "t" + (aliases.size() + 1);
            if (names.put(demand.task().id(), alias) != null) {
                throw new IllegalArgumentException("INVALID_SNAPSHOT");
            }
            aliases.put(alias, demand.task().id());
        }
        for (Tool tool : Tool.values()) {
            callbacks.put(tool, new ToolCallback() {
                @Override
                public ToolDefinition getToolDefinition() {
                    return tool.definition;
                }

                @Override
                public String call(String arguments) {
                    return invoke(tool, arguments);
                }
            });
        }
    }

    static String contract() {
        var contract = new StringBuilder();
        for (Tool tool : Tool.values()) {
            var definition = tool.definition;
            contract.append(definition.name()).append('\n').append(definition.description()).append('\n')
                    .append(definition.inputSchema()).append('\n');
        }
        return contract.toString();
    }

    List<ToolCallback> callbacks() {
        return List.copyOf(callbacks.values());
    }

    List<ToolCallback> plannerCallbacks() {
        return List.of(callbacks.get(Tool.DEMAND), callbacks.get(Tool.CAPACITY),
                callbacks.get(Tool.BASELINE), callbacks.get(Tool.VALIDATE));
    }

    synchronized PlanningEngine.Result candidate(String reference) {
        return candidates.get(reference);
    }

    synchronized boolean hasVerifiedCandidate() {
        return !candidates.isEmpty();
    }

    synchronized Map<String, Object> repairContext(String reference) {
        var candidate = candidates.get(reference);
        if (candidate != null) {
            var rows = candidate.allocations().stream()
                    .filter(a -> names.containsKey(a.taskId()) && !a.pinned() && !a.checkedIn())
                    .map(a -> Map.of("task", names.get(a.taskId()),
                            "start", java.time.Duration.between(origin, a.start()).toMinutes(),
                            "end", java.time.Duration.between(origin, a.end()).toMinutes())).toList();
            return Map.of("candidateRef", reference, "allocations", rows,
                    "warnings", candidate.warnings().stream().map(PlanningEngine.Finding::code)
                            .distinct().sorted().toList());
        }
        var violations = attempts.get(reference);
        return violations == null ? null : Map.of("attemptRef", reference, "violations", violations);
    }

    String userContext() {
        String preferredPeriod = snapshot.preferredPeriod();
        return JSON.writeValueAsString(Map.of(
                "cutoff", PlanningProviderRows.cutoffMinute(origin, snapshot.cutoff()),
                "dailyCap", snapshot.dailyCapMinutes(),
                "preferredDuration", snapshot.preferredDurationMinutes(),
                "preferredPeriod", Set.of("MORNING", "AFTERNOON", "EVENING").contains(preferredPeriod)
                        ? preferredPeriod : "ANY"));
    }

    String dispatch(Tool tool, String arguments) {
        return callbacks.get(tool).call(arguments);
    }

    synchronized String dispatchPlanner(Tool tool, String arguments, int ordinal) {
        grantOrder = ordinal;
        try {
            return invoke(tool, arguments);
        } finally {
            grantOrder = 0;
        }
    }

    String lastError() {
        return lastError;
    }

    String lastFingerprint() {
        return lastFingerprint;
    }

    PlanningEngine.Result submitted() {
        return submitted;
    }

    int callbacksStarted() {
        return callbacksStarted;
    }

    private synchronized String invoke(Tool tool, String arguments) {
        callbacksStarted++;
        JsonNode parsed = parse(arguments);
        String fingerprint = parsed == null ? SingleAgentLoop.malformedArguments(arguments)
                : SingleAgentLoop.canonicalArguments(parsed);
        Reply reply;
        try {
            reply = run(tool, parsed);
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException invalid) {
            reply = Reply.error(INVALID_ARGUMENTS);
        }
        String body = JSON.writeValueAsString(reply.data());
        if (bytes(body) > context.agentPolicy().maxToolBytes()) {
            reply = Reply.error(RESULT_LIMIT);
            body = JSON.writeValueAsString(reply.data());
        }
        lastError = reply.error();
        String outcome = lastError == null ? "OK" : lastError;
        if (tool == Tool.VALIDATE && reply.data().containsKey("violations")) {
            outcome += ":" + reply.data().get("violations");
        }
        lastFingerprint = tool.toolName() + "|" + fingerprint + "|" + outcome;
        return body;
    }

    private static JsonNode parse(String arguments) {
        try {
            return JSON.readTree(arguments);
        } catch (tools.jackson.core.JacksonException malformed) {
            return null;
        }
    }

    private Reply run(Tool tool, JsonNode arguments) {
        return switch (tool) {
            case DEMAND -> {
                PlanningProviderRows.exact(arguments, Set.of());
                yield demand();
            }
            case CAPACITY -> {
                PlanningProviderRows.exact(arguments, Set.of());
                yield capacity();
            }
            case BASELINE -> {
                PlanningProviderRows.exact(arguments, Set.of());
                yield baseline();
            }
            case VALIDATE -> validate(arguments);
            case SUBMIT -> submit(arguments);
        };
    }

    private Reply demand() {
        return Reply.ok(Map.of("tasks", demands.stream().map(demand -> {
            var task = demand.task();
            return Map.of("task", names.get(task.id()), "deadline", minute(task.deadline()),
                    "importance", task.importance(), "remainingMinutes", task.remainingMinutes(),
                    "reservedOtherWeeksMinutes", task.reservedOtherWeeksMinutes(),
                    "protectedMinutes", demand.protectedMinutes(), "unscheduledMinutes", demand.unscheduledMinutes());
        }).toList()));
    }

    private Reply capacity() {
        var days = PlanningAgentFacts.capacity(snapshot).stream().map(day ->
                Map.of("day", day.day(), "dailyRemaining", day.dailyRemaining(),
                        "upperBoundMinutes", day.upperBoundMinutes(), "free", day.free().stream()
                                .map(interval -> List.of(minute(interval.start()), minute(interval.end())))
                                .toList())).toList();
        return Reply.ok(Map.of("kind", "UPPER_BOUND", "days", days));
    }

    private Reply baseline() {
        if (baseline == null) {
            baseline = PlanningEngine.generate(snapshot);
        }
        if (!baseline.valid()) {
            return Reply.error("BASELINE_INVALID");
        }
        var minutes = PlanningAgentFacts.baselineMinutes(snapshot, baseline);
        return Reply.ok(Map.of("totals", demands.stream().map(demand -> {
            long id = demand.task().id();
            return Map.of("task", names.get(id), "minutes", minutes.getOrDefault(id, 0));
        }).toList()));
    }

    private Reply validate(JsonNode arguments) {
        PlanningProviderRows.exact(arguments, Set.of("allocations"));
        var rows = arguments.get("allocations");
        if (!rows.isArray() || rows.size() > context.agentPolicy().maxAllocations()) {
            return Reply.error(INVALID_ARGUMENTS);
        }
        var allocations = PlanningProviderRows.parse(snapshot, origin, aliases, arguments);
        var verified = PlanningEngine.validate(snapshot, allocations);
        if (!verified.valid()) {
            String code = "VALIDATION_FAILED";
            var violations = verified.violations().stream().map(PlanningEngine.Finding::code)
                    .distinct().sorted().toList();
            String attemptRef = "a_" + UUID.randomUUID();
            attempts.put(attemptRef, violations);
            return new Reply(code, Map.of(CODE, code, "violations", violations,
                    "attemptRef", attemptRef,
                    "minimumCutoff", PlanningProviderRows.cutoffMinute(origin, snapshot.cutoff())));
        }
        if (!(grantOrder > 0 ? context.registerCandidate(verified, grantOrder) : context.registerCandidate(verified))) {
            return Reply.error(COMPUTE_DEADLINE);
        }
        String reference = "c_" + UUID.randomUUID();
        candidates.put(reference, verified);
        return Reply.ok(Map.of(CODE, "VALIDATED", CANDIDATE_REF, reference));
    }

    private Reply submit(JsonNode arguments) {
        PlanningProviderRows.exact(arguments, Set.of(CANDIDATE_REF));
        var reference = arguments.get(CANDIDATE_REF);
        if (!reference.isTextual() || reference.asString().length() > 38) {
            return Reply.error(INVALID_ARGUMENTS);
        }
        PlanningEngine.Result candidate = candidates.get(reference.asString());
        if (candidate == null) {
            return Reply.error("UNKNOWN_CANDIDATE");
        }
        if (!context.trySubmitCandidate(candidate)) {
            return Reply.error(COMPUTE_DEADLINE);
        }
        submitted = candidate;
        return Reply.ok(Map.of(CODE, "SUBMITTED"));
    }

    static int bytes(String message) {
        return message.getBytes(StandardCharsets.UTF_8).length;
    }

    private long minute(LocalDateTime timestamp) {
        return Duration.between(origin, timestamp).toMinutes();
    }
}
