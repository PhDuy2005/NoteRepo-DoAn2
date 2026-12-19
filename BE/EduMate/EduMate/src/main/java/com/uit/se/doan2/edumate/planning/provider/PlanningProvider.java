package com.uit.se.doan2.edumate.planning.provider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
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
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

@Service
public class PlanningProvider {
    private static final String PROVIDER_OLLAMA = "ollama";
    private static final String FIELD_START = "start";
    private static final String FIELD_END = "end";

    public static final String PROMPT_VERSION = "w6-v3";
    private static final String RETRY_INSTRUCTION =
            "Previous attempt was invalid. Follow the schema and constraints exactly.";

    public static String promptHash() {
        try {
            String template =
                    instruction("PROFILE")
                            + "\n"
                            + instruction("PLANNING")
                            + "\n"
                            + instruction("REVIEW")
                            + "\n"
                            + RETRY_INSTRUCTION + "\n" + PlanningProviderRows.CUTOFF_FEEDBACK
                            + "\n" + PlanningProviderRows.VALIDATION_FEEDBACK
                            + "\n" + PlanningReview.feedbackTemplate();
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
    private TraceRecorder trace;
    private record CallContext(TraceContext runId, int attempt) {}
    @FunctionalInterface
    private interface ContextTransport {
        String call(String role, String input, Instant deadline, CallContext context) throws Exception;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setTraceRecorder(TraceRecorder trace) {
        this.trace = trace;
    }

    public TraceContext startTrace() {
        return trace == null || !trace.isEnabled() ? null
                : trace.start(new TraceVersions(
                        promptHash(), null, modelName));
    }

    private final ContextTransport transport;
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
                (role, input, deadline, context) ->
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
                                deadline, context);
        this.maxRepairs = Math.max(0, Math.min(3, maxRepairs));
        this.modelName = provider.equals(PROVIDER_OLLAMA) && !ollamaModel.isBlank() ? ollamaModel : model;
    }

    public PlanningProvider(Transport transport) {
        this.transport = (role, input, deadline, context) -> transport.call(role, input, deadline);
        this.maxRepairs = 3;
        this.modelName = "test-transport";
    }

    public String modelName() {
        return modelName;
    }

    public Result generate(PlanningSnapshot snapshot, Instant deadline) {
        return generate(snapshot, deadline, null);
    }

    public Result generate(PlanningSnapshot snapshot, Instant deadline, TraceContext runId) {
        String cutoffFeedback = "";
        for (int attempt = 1;
                attempt <= maxRepairs + 1 && Instant.now().isBefore(deadline);
                attempt++) {
            String[] stage = {"INPUT"};
            long started = System.nanoTime();
            try {
                return attempt(snapshot, deadline, attempt, stage, runId, cutoffFeedback);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception failure) {
                cutoffFeedback = failure instanceof PlanningProviderRows.RepairableViolation violation
                        ? violation.feedback() : "";
                java.util.logging.Logger.getLogger(PlanningProvider.class.getName())
                        .info(
                                "planning provider attempt="
                                        + attempt
                                        + " stage="
                                        + stage[0]
                                        + " traceId="
                                        + (runId == null ? "-" : runId.id())
                                        + " failure="
                                        + failure.getClass().getSimpleName()
                                        + " elapsedMs="
                                        + (System.nanoTime() - started) / 1000000);
            }
        }
        return new Result(
                fallback(snapshot, runId).allocations(),
                "RULE_BASED",
                modelName,
                "PROVIDER_UNAVAILABLE_OR_INVALID");
    }

    public PlanningEngine.Result fallback(PlanningSnapshot snapshot,
            TraceContext runId) {
        return PlanningEngine.generate(snapshot, validated -> {
            if (trace != null && runId != null) {
                trace.recordVerifier(runId, validated.valid(), validated.violations(),
                        Map.of("role", "verifier", "decision", validated.valid()
                                ? "accepted_by_validator" : "rejected_by_validator"));
            }
        });
    }

    private Result attempt(PlanningSnapshot snapshot, Instant deadline, int attempt,
            String[] stage, TraceContext runId, String cutoffFeedback)
            throws Exception {

        validateSnapshot(snapshot);
        LocalDateTime origin = snapshot.weekStart().atStartOfDay();
        Map<String, Long> aliases = new HashMap<>();
        String input = buildInput(snapshot, origin, aliases);
        if (attempt > 1) {
            input += "\n" + RETRY_INSTRUCTION + cutoffFeedback;
        }
        stage[0] = "PROFILE";
        JsonNode profile = parse(call("PROFILE", input, deadline, runId, attempt));
        PlanningProviderRows.exact(profile, Set.of("order"));
        JsonNode order = profile.get("order");
        PlanningProviderRows.validateOrder(order, aliases, snapshot);
        stage[0] = "PLANNING";
        JsonNode plan = parse(call("PLANNING", input + "\nPROFILE:" + profile, deadline, runId, attempt));
        List<Allocation> allocations = PlanningProviderRows.parse(snapshot, origin, aliases, plan);
        stage[0] = "VALIDATION";
        long cutoffVerifyStarted = System.nanoTime();
        var cutoffValidation = PlanningEngine.validate(snapshot, allocations);
        long cutoffVerifyDuration = (System.nanoTime() - cutoffVerifyStarted) / 1000000;
        var validationFailure =
                PlanningProviderRows.validationViolation(snapshot, origin, allocations, cutoffValidation);
        recordValidation(runId, cutoffValidation, attempt, cutoffVerifyDuration);
        if (validationFailure != null) {
            throw validationFailure;
        }
        stage[0] = "REVIEW";
        JsonNode review =
                parse(call("REVIEW", input + "\nPROFILE:" + profile + "\nPLAN:" + plan, deadline, runId, attempt));
        var assessment = PlanningReview.evaluate(review);
        if (!assessment.approved()) {
            throw new PlanningProviderRows.RepairableViolation(assessment.feedback());
        }
        if (!Instant.now().isBefore(deadline)) {
            throw new IllegalArgumentException();
        }
        return new Result(cutoffValidation.allocations(), "AI", modelName, "NONE");
    }

    private void recordValidation(TraceContext runId, PlanningEngine.Result validated, int attempt,
            long durationMs) {
        if (trace != null && runId != null) {
            trace.recordVerifier(runId, validated.valid(), validated.violations(),
                    Map.of("attempt", attempt, "duration_ms", durationMs,
                            "decision", validated.valid() ? "accepted_by_validator" : "rejected_by_validator"));
        }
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
        List<Map<String, Object>> protectedRows = PlanningProviderRows.protectedRows(snapshot, origin, aliases);
        return
                mapper.writeValueAsString(
                        Map.of(
                                "tasks",
                                tasks,
                                "busy",
                                busy,
                                "protected",
                                protectedRows,
                                "requiredOrder",
                                PlanningProviderRows.requiredOrder(snapshot, aliases),
                                "cutoff",
                                PlanningProviderRows.cutoffMinute(origin, snapshot.cutoff()),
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

    private static void validateSnapshot(PlanningSnapshot snapshot) {
        if (snapshot.tasks().size() > 512
                || snapshot.unavailable().size() > 1024
                || snapshot.protectedAllocations().size() > 512) {
            throw new IllegalArgumentException();
        }
    }

    private String call(String role, String input, Instant deadline, TraceContext runId, int attempt)
            throws Exception {
        if (!Instant.now().isBefore(deadline)) {
            throw new IllegalStateException();
        }
        String response = transport.call(role, input, deadline, new CallContext(runId, attempt));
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
            Instant deadline, CallContext context)
            throws Exception {
        if (!PlanningProviderConfiguration.validProvider(provider, endpoint, model)) {
            throw new IllegalStateException();
        }
        endpoint = PlanningProviderConfiguration.resolveEndpoint(provider, endpoint);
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
        return PlanningModelTracer.call(chat, instruction + "\n" + input, role,
                context == null ? 0 : context.attempt(), trace, context == null ? null : context.runId());
    }

    private static String instruction(String role) {
        return switch (role) {
            case "PROFILE" ->
                    "Return JSON only: {\"order\":[task aliases in priority order]}."
                            + " Copy requiredOrder exactly, including every task once."
                            + " The order uses deadline ascending, importance descending, then task ID ascending.";
            case "PLANNING" ->
                    "Return JSON only:"
                        + " {\"allocations\":[{\"task\":alias,\"start\":minute,\"end\":minute}]}."
                        + " All date/time offsets are integer minutes since Monday 00:00 of the"
                        + " planning week in the schedule timezone. Every allocation start must"
                        + " be greater than or equal to cutoff."
                        + " Return only new allocations for eligible task aliases, never protected rows."
                        + " Protected rows are preserved automatically and include historical rows;"
                        + " their durations count toward daily usage and rows with countsTowardDemand true"
                        + " count toward their task demand. New sessions must lie within one local day and"
                        + " planning week, avoid ambiguous timezone transitions, end by task deadline,"
                        + " avoid busy intervals and protected sessions, and have 15 minute gaps between"
                        + " sessions on the same local day."
                        + " Each duration is 30 to 180 whole minutes. Daily cap includes protected time."
                        + " Total planned demand plus reserved must not exceed remaining."
                        + " For eligible tasks in requiredOrder, the allocation totals vector must be"
                        + " lexicographically at least the deterministic fallback baseline (BR-PLAN-006)."
                        + " preferredDuration and preferredPeriod are soft preferences.";
            case "REVIEW" -> PlanningReview.instruction();
            default -> throw new IllegalArgumentException();
        };
    }
}
