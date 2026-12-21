package com.uit.se.doan2.edumate.planning.provider;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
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
        var provider = new PlanningProvider(kind, endpoint, model, key);
        var trace = new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
        var traceContext = trace.start(new TraceVersions("w6.4-canary", null, model));
        var strategy = new MultiAgentPlanningStrategy(provider, trace);
        try {
            Instant now = Instant.now();
            var policy = provider.currentPolicy(PlanningStrategyType.MULTI_AGENT, now,
                    now.plusSeconds(55), now.plusSeconds(60));
            var result = strategy.execute(SingleAgentHttpFixture.snapshot(11, 90231, 540),
                    new PlanningExecutionContext(policy, traceContext, Clock.systemUTC()));
            var path = directory.resolve(traceContext.id() + ".jsonl");
            String evidence = Files.exists(path) ? Files.readString(path) : "";
            long calls = evidence.lines().filter(line -> line.contains("\"type\":\"transport_span\"")).count();
            boolean critic = evidence.contains("\"role\":\"critic\"");
            System.out.printf("W6.4_NATIVE provider=%s calls=%d critic=%s submitted=%s%n",
                    kind, calls, critic, result != null);
            assumeTrue(result != null, "Provider did not complete the supervisor round trip");
            assertTrue(result.valid());
        } finally {
            strategy.shutdown();
        }
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value;
    }
}
