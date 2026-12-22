package com.uit.se.doan2.edumate.planning.provider;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningAgentFacts;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

/** Explicitly opted-in synthetic W6.4 observation; no provider payloads are printed. */
@EnabledIfEnvironmentVariable(named = "W64_NATIVE_CANARY_PROVIDER", matches = "openai|ollama")
class MultiAgentNativeCanaryTest {
    @Test
    void observesSupervisorRoundTrip(@TempDir Path directory) throws Exception {
        String kind = env("W64_NATIVE_CANARY_PROVIDER");
        String prefix = "openai".equals(kind) ? "OPENAI_" : "OLLAMA_";
        String endpoint = env(prefix + "BASE_URL");
        String model = env(prefix + "MODEL");
        String key = "openai".equals(kind) ? env("OPENAI_API_KEY") : "";
        assumeTrue(!endpoint.isBlank() && !model.isBlank(), "Provider endpoint and model are required");
        String repeats = env("W65_MULTI_TRIALS");
        if (repeats.isBlank()) {
            assertTrue(runTrial(directory, kind, endpoint, model, key, 1), "Canary needs a valid submission");
            return;
        }
        int trials = Integer.parseInt(repeats);
        assertTrue(trials >= 10 && trials <= 20, "Evaluation requires 10 to 20 trials");
        assertTrue(endpoint.matches("http://127\\.0\\.0\\.1:[0-9]+/v1"), "Evaluation needs the local capture proxy");
        for (int trial = 1; trial <= trials; trial++) {
            runTrial(directory, kind, endpoint + "/trial/" + trial, model, key, trial);
        }
    }

    private static boolean runTrial(Path directory, String kind, String endpoint, String model, String key, int trial)
            throws Exception {
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var traceContext = trace.start(new TraceVersions("w6.4-canary", null, model));
        try (var runtime = new AnnotationConfigApplicationContext()) {
            runtime.getEnvironment().getPropertySources().addFirst(new MapPropertySource("canaryProvider", Map.of(
                    "edumate.planning.provider", kind,
                    "edumate.planning.endpoint", endpoint,
                    "edumate.planning.model", model,
                    "edumate.planning.api-key", key)));
            runtime.registerBean(PropertySourcesPlaceholderConfigurer.class);
            runtime.registerBean(TraceRecorder.class, () -> trace);
            runtime.register(PlanningProvider.class);
            runtime.refresh();
            return executeTrial(directory, runtime.getBean(PlanningProvider.class), trace, traceContext, trial);
        }
    }

    private static boolean executeTrial(Path directory, PlanningProvider provider, TraceRecorder trace,
            TraceContext traceContext, int trial) throws Exception {
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            Instant now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, now,
                    now.plusSeconds(55), now.plusSeconds(60));
            System.out.printf("W6.4_NATIVE policyVersion=%s plannerTurns=%d computeSeconds=%d executionSeconds=%d%n",
                    policy.multiAgentPolicy().version(), policy.multiAgentPolicy().maxPlannerTurns(),
                    Duration.between(now, policy.computeDeadline()).toSeconds(),
                    Duration.between(now, policy.executionDeadline()).toSeconds());
            var snapshot = SingleAgentHttpFixture.snapshot(11, 90231, 540);
            var context = new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
            long started = System.nanoTime();
            var result = strategy.execute(snapshot, context);
            long elapsedMs = Duration.ofNanos(System.nanoTime() - started).toMillis();
            var path = directory.resolve(traceContext.id() + ".jsonl");
            String evidence = Files.exists(path) ? Files.readString(path) : "";
            long calls = evidence.lines().filter(line -> line.contains("\"type\":\"transport_span\"")).count();
            boolean critic = evidence.contains("\"role\":\"critic\"");
            System.out.printf("W6.4_NATIVE provider=%s calls=%d critic=%s submitted=%s%n",
                    env("W64_NATIVE_CANARY_PROVIDER"), calls, critic, result != null);
            reportTrial(trial, traceContext.id(), elapsedMs, context, snapshot, result);
            return result != null && result.valid();
        } finally {
            strategy.shutdown();
        }
    }

    private static void reportTrial(int trial, Object traceId, long elapsedMs, PlanningExecutionContext context,
            PlanningSnapshot snapshot, PlanningEngine.Result result) {
        var allocated = result == null ? Map.<Long, Integer>of() : PlanningAgentFacts.baselineMinutes(snapshot, result);
        var demands = PlanningAgentFacts.demands(snapshot);
        int requested = demands.stream().mapToInt(PlanningAgentFacts.Demand::unscheduledMinutes).sum();
        int satisfied = demands.stream().mapToInt(demand ->
                Math.min(demand.unscheduledMinutes(), allocated.getOrDefault(demand.task().id(), 0))).sum();
        String stop = ReflectionTestUtils.invokeMethod(context, "stopReason");
        String status = result == null ? "NO_SUBMISSION" : result.valid() ? "VALID_SUBMISSION" : "INVALID_SUBMISSION";
        var warnings = result == null ? List.of()
                : result.warnings().stream().map(PlanningEngine.Finding::code).toList();
        System.out.println("W65_TRIAL " + SingleAgentTools.JSON.writeValueAsString(Map.of(
                "trial", trial, "traceId", traceId.toString(), "latencyMs", elapsedMs, "status", status,
                "stopReason", stop == null ? "" : stop, "demandMinutes", requested, "satisfiedMinutes", satisfied,
                "warningCodes", warnings)));
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value;
    }
}
