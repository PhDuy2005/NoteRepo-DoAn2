package com.uit.se.doan2.edumate.planning.provider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

@Service
public class PlanningProvider {
    private static final String PROVIDER_OLLAMA = "ollama";
    private static final String FIELD_START = "start";
    private static final String FIELD_END = "end";

    public static final String PROMPT_VERSION = "w6.2-workflow-v1";
    private static final String MULTI_AGENT_POLICY_VERSION = "w6.4-pilot-v3";
    private static final int DEFAULT_MULTI_PLANNER_TURNS = 6;
    private static final String RETRY_INSTRUCTION =
            "Previous attempt was invalid. Follow the schema and constraints exactly.";

    public static String promptHash() {
        return PlanningProviderConfiguration.identity(instruction() + "\n" + RETRY_INSTRUCTION + "\n"
                + PlanningProviderRows.CUTOFF_FEEDBACK + "\n" + PlanningProviderRows.VALIDATION_FEEDBACK);
    }

    public record Result(
            List<Allocation> allocations, String provenance, String model, String fallbackReason) {
        public Result {
            allocations = List.copyOf(allocations);
            model = model == null ? "unknown" : model;
            fallbackReason = fallbackReason == null ? "NONE" : fallbackReason;
        }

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
    private record CallContext(TraceContext runId, int attempt,
            PlanningExecutionContext execution) {}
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
    private final String providerName;
    private final String routeIdentity;
    private final PlanningNativeTransport nativeTransport;
    private final boolean nativeConfigured;
    private final Supplier<OpenAiHttpClientBuilderCustomizer> turnHttp;
    @Value("${edumate.planning.multi-agent.max-model-calls:20}")
    private int multiModelCalls = 20;
    @Value("${edumate.planning.multi-agent.max-tool-calls:20}")
    private int multiToolCalls = 20;
    @Value("${edumate.planning.multi-agent.max-delegations:6}")
    private int multiDelegations = 6;
    @Value("${edumate.planning.multi-agent.max-supervisor-turns:8}")
    private int multiSupervisorTurns = 8;
    @Value("${edumate.planning.multi-agent.max-planner-turns:" + DEFAULT_MULTI_PLANNER_TURNS + "}")
    private int multiPlannerTurns = DEFAULT_MULTI_PLANNER_TURNS;
    @Value("${edumate.planning.multi-agent.max-critic-turns:1}")
    private int multiCriticTurns = 1;
    @Value("${edumate.planning.multi-agent.max-planner-delegations:4}")
    private int multiPlannerDelegations = 4;
    @Value("${edumate.planning.multi-agent.max-critic-delegations:2}")
    private int multiCriticDelegations = 2;
    @Value("${edumate.planning.multi-agent.app-slots:2}")
    private int multiAppSlots = 2;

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
        this(provider, endpoint, model, key, ollamaEndpoint, ollamaModel, maxRepairs, () -> builder -> { });
    }

    PlanningProvider(String provider, String endpoint, String model, String key,
            String ollamaEndpoint, String ollamaModel, int maxRepairs,
            Supplier<OpenAiHttpClientBuilderCustomizer> turnHttp) {
        boolean ollama = PROVIDER_OLLAMA.equals(provider);
        String effectiveEndpoint = PlanningProviderConfiguration.resolveEndpoint(provider,
                ollama && !ollamaEndpoint.isBlank() ? ollamaEndpoint : endpoint);
        this.providerName = provider;
        this.routeIdentity = PlanningProviderConfiguration.identity(effectiveEndpoint);
        this.maxRepairs = Math.clamp(maxRepairs, 0, 3);
        this.modelName = ollama && !ollamaModel.isBlank() ? ollamaModel : model;
        this.nativeConfigured = PlanningProviderConfiguration.validProvider(provider, effectiveEndpoint, modelName);
        this.turnHttp = turnHttp;
        this.nativeTransport = new PlanningNativeTransport(provider, effectiveEndpoint, modelName,
                ollama ? "" : key, turnHttp);
        this.transport = (role, input, deadline, context) -> request(effectiveEndpoint, ollama ? "" : key,
                role, input, deadline, context);
    }

    public PlanningProvider(Transport transport) {
        this.transport = (role, input, deadline, context) -> {
            startAttempt(context);
            return transport.call(role, input, deadline);
        };
        this.maxRepairs = 3;
        this.modelName = "test-transport";
        this.providerName = "test";
        this.routeIdentity = "test";
        this.nativeTransport = null;
        this.nativeConfigured = false;
        this.turnHttp = () -> builder -> { };
    }

    public PlanningRunPolicy currentPolicy(PlanningStrategyType strategy,
            Instant acceptedAt, Instant computeDeadline, Instant executionDeadline) {
        if (strategy == PlanningStrategyType.WORKFLOW) {
            return new PlanningRunPolicy(strategy, acceptedAt, computeDeadline, executionDeadline, maxRepairs,
                    providerName, modelName, routeIdentity, PROMPT_VERSION, promptHash(), PlanningEngine.RULES_VERSION);
        }
        if (strategy == PlanningStrategyType.SINGLE_AGENT) {
            return new PlanningRunPolicy(strategy, acceptedAt, computeDeadline, executionDeadline, maxRepairs,
                    providerName, modelName, routeIdentity, SingleAgentPlanningStrategy.PROMPT_VERSION,
                    SingleAgentPlanningStrategy.promptHash(), PlanningEngine.RULES_VERSION,
                    PlanningRunPolicy.AgentPolicy.current());
        }
        if (strategy == PlanningStrategyType.MULTI_AGENT) {
            var pilot = new PlanningRunPolicy.MultiAgentPolicy(MULTI_AGENT_POLICY_VERSION, multiModelCalls,
                    multiToolCalls, multiDelegations, multiSupervisorTurns, multiPlannerTurns,
                    multiCriticTurns, multiPlannerDelegations, multiCriticDelegations, multiAppSlots);
            return new PlanningRunPolicy(strategy, acceptedAt, computeDeadline, executionDeadline, maxRepairs,
                    providerName, modelName, routeIdentity, MultiAgentPlanningStrategy.PROMPT_VERSION,
                    MultiAgentPlanningStrategy.promptHash(), PlanningEngine.RULES_VERSION,
                    PlanningRunPolicy.AgentPolicy.current(), pilot);
        }
        return new PlanningRunPolicy(strategy, acceptedAt, computeDeadline, executionDeadline, 0,
                null, null, null, null, null, PlanningEngine.RULES_VERSION);
    }

    public boolean policyAvailable(PlanningRunPolicy policy) {
        return policy != null && ((policy.strategy() != PlanningStrategyType.SINGLE_AGENT
                && policy.strategy() != PlanningStrategyType.MULTI_AGENT) || nativeConfigured)
                && (policy.strategy() != PlanningStrategyType.MULTI_AGENT || validPilot(policy.multiAgentPolicy()))
                && policy.equals(currentPolicy(policy.strategy(), policy.acceptedAt(),
                        policy.computeDeadline(), policy.executionDeadline()));
    }

    private static boolean validPilot(PlanningRunPolicy.MultiAgentPolicy p) {
        return p != null && MULTI_AGENT_POLICY_VERSION.equals(p.version()) && p.maxModelCalls() > 0
                && p.maxToolCalls() > 0 && p.maxDelegations() > 0 && p.maxSupervisorTurns() > 0
                && p.maxPlannerTurns() > 0 && p.maxCriticTurns() > 0 && p.maxPlannerDelegations() > 0
                && p.maxCriticDelegations() > 0 && p.appSlots() > 0 && p.appSlots() <= 64;
    }
    public String modelName() {
        return modelName;
    }

    PlanningNativeTransport nativeTransport() {
        return nativeTransport;
    }

    public Result generate(PlanningSnapshot snapshot, Instant deadline) {
        return generate(snapshot, deadline, null);
    }

    public Result generate(PlanningSnapshot snapshot, Instant deadline, TraceContext runId) {
        var result = generateWorkflow(snapshot, deadline, runId, null);
        return new Result(result.allocations(), "AI", modelName, "NONE");
    }

    public PlanningEngine.Result generateWorkflow(PlanningSnapshot snapshot, Instant deadline, TraceContext runId,
            PlanningExecutionContext execution) {
        String cutoffFeedback = "";
        for (int attempt = 1;
                attempt <= maxRepairs + 1 && Instant.now().isBefore(deadline);
                attempt++) {
            String[] stage = {"INPUT"};
            long started = System.nanoTime();
            try {
                return attempt(snapshot, deadline, attempt, stage, runId, cutoffFeedback, execution);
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
        throw new IllegalStateException("PROVIDER_UNAVAILABLE_OR_INVALID");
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

    private PlanningEngine.Result attempt(PlanningSnapshot snapshot, Instant deadline, int attempt,
            String[] stage, TraceContext runId, String cutoffFeedback,
            PlanningExecutionContext execution)
            throws Exception {

        validateSnapshot(snapshot);
        LocalDateTime origin = snapshot.weekStart().atStartOfDay();
        Map<String, Long> aliases = new HashMap<>();
        String input = buildInput(snapshot, origin, aliases);
        if (attempt > 1) {
            input += "\n" + RETRY_INSTRUCTION + cutoffFeedback;
        }
        stage[0] = "PLANNING";
        JsonNode plan = parse(call("PLANNING", input, deadline, runId, attempt, execution));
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
        if (!candidateAccepted(deadline, execution, cutoffValidation)) {
            throw new IllegalStateException("COMPUTE_DEADLINE");
        }
        return cutoffValidation;
    }

    private boolean candidateAccepted(Instant deadline, PlanningExecutionContext execution,
            PlanningEngine.Result result) {
        return Instant.now().isBefore(deadline)
                && (execution == null || execution.registerCandidate(result));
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

    private String call(String role, String input, Instant deadline, TraceContext runId,
            int attempt, PlanningExecutionContext execution)
            throws Exception {
        if (!Instant.now().isBefore(deadline)) {
            throw new IllegalStateException();
        }
        String response = transport.call(role, input, deadline, new CallContext(runId, attempt, execution));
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
            String endpoint,
            String key,
            String role,
            String input,
            Instant deadline, CallContext context) {
        var invocation = "workflow-" + java.util.UUID.randomUUID();
        var active = new java.util.concurrent.atomic.AtomicReference<okhttp3.Call>();
        var execution = context.execution();
        var chat = PlanningProviderConfiguration.chat(providerName, endpoint, modelName, key, deadline,
                execution, invocation, active, turnHttp.get());
        try {
            startAttempt(context);
            return PlanningModelTracer.call(chat, instruction() + "\n" + input, role,
                    context.attempt(), trace, context.runId(), execution);
        } finally {
            if (execution != null && active.get() != null) {
                execution.unregisterTransport(invocation, active.get());
            }
        }
    }

    private static void startAttempt(CallContext context) {
        if (context.execution() != null
                && !context.execution().tryStartModelAttempt(context.attempt())) {
            throw new IllegalStateException("COMPUTE_DEADLINE");
        }
    }

    private static String instruction() {
        return "Return JSON only:"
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
    }
}
