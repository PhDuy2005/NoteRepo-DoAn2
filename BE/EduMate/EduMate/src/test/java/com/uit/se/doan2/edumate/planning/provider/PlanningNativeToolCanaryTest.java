package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.SingleAgentTools.Tool;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

/** Opt-in synthetic native-tool observations. Emits safe labels and timings, never provider payloads. */
@EnabledIfEnvironmentVariable(named = "W63_NATIVE_CANARY_PROVIDER", matches = "openai|ollama")
class PlanningNativeToolCanaryTest {
    private static final String TIMEOUT = "COMPUTE_DEADLINE";
    private static final String OPENAI = "openai";

    @Test
    void requestsConcurrentlyReadValidateAndSubmit(@TempDir Path directory) throws Exception {
        Config config = config();
        var first = SingleAgentHttpFixture.snapshot(11, 90231, 540);
        var second = SingleAgentHttpFixture.snapshot(12, 90232, 720);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var trace = trace(directory);
            var a = pool.submit(() -> run(config, first, trace, Duration.ofSeconds(55), directory));
            var b = pool.submit(() -> run(config, second, trace, Duration.ofSeconds(55), directory));
            assertThat(a.get(60, TimeUnit.SECONDS)).as("first isolated fixture").isTrue();
            assertThat(b.get(60, TimeUnit.SECONDS)).as("second isolated fixture").isTrue();
        }
    }

    @Test
    void observesInvalidArgumentsIfProviderLetsModelSendThem() {
        Config config = config();
        var context = context(config, null, Duration.ofSeconds(55));
        var tools = new SingleAgentTools(SingleAgentHttpFixture.snapshot(11, 90231, 540), context);
        long started = System.nanoTime();
        var turn = config.provider().nativeTransport().call(List.of(
                new SystemMessage("Run a synthetic protocol diagnostic. Call read_demand once with "
                        + "an intentionally extra field named fixture set to true. Use a tool call."),
                new UserMessage("{}")), tools.callbacks(), context, null);
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        log(config, "INVALID_ARGUMENTS", turn.reason() == null ? "NATIVE_CALL" : turn.reason(), turn.step(), elapsed);
        assertThat(turn.reason()).as("native diagnostic returned").isNull();
        var call = turn.response().getResult().getOutput().getToolCalls().getFirst();
        if (Tool.DEMAND.toolName().equals(call.name())) {
            if (context.tryStartAgentTool(turn.step(), false).allowed()) {
                tools.dispatch(Tool.DEMAND, call.arguments());
            }
        }
        assumeTrue(tools.lastError() != null, "Provider produced no invalid accepted diagnostic call");
        assertThat(tools.lastError()).isEqualTo("INVALID_ARGUMENTS");
        log(config, "INVALID_ARGUMENTS", "REJECTED", turn.step(), elapsed);
    }

    @Test
    void boundedRequestTimesOutAndAdapterAcceptsNextRequest(@TempDir Path directory) throws Exception {
        Config config = config();
        var snapshot = SingleAgentHttpFixture.snapshot(11, 90231, 540);
        var trace = trace(directory);
        // A cold JVM can consume a sub-second budget before any real SDK request starts.
        var warmContext = context(config, null, Duration.ofSeconds(15));
        var warmTools = new SingleAgentTools(snapshot, warmContext);
        var warmTurn = diagnostic(config, warmContext, warmTools, null);
        assertThat(warmTurn.reason()).as("warm native call").isNull();
        var shortTrace = trace.start(new TraceVersions("w6.3-canary", null, config.model()));
        var context = context(config, shortTrace, Duration.ofMillis(700));
        var tools = new SingleAgentTools(snapshot, context);
        long started = System.nanoTime();
        var turn = diagnostic(config, context, tools, trace);
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        log(config, "SHORT_TIMEOUT", turn.reason() == null ? "NATIVE_CALL" : turn.reason(), turn.step(), elapsed);
        assumeTrue(turn.step() > 0 && TIMEOUT.equals(turn.reason()), "No in-flight timeout was observed");
        assertThat(elapsed).isLessThan(2500);
        assertThat(run(config, snapshot, trace, Duration.ofSeconds(55), directory))
                .as("next independent request").isTrue();
    }

    private static PlanningNativeTransport.Turn diagnostic(Config config, PlanningExecutionContext context,
            SingleAgentTools tools, TraceRecorder trace) {
        return config.provider().nativeTransport().call(List.of(
                new SystemMessage("Read the supplied synthetic planning facts using a single tool call."),
                new UserMessage("{}")), tools.callbacks(), context, trace);
    }

    private static boolean run(Config config, PlanningSnapshot snapshot, TraceRecorder trace,
            Duration limit, Path directory) throws Exception {
        var traceContext = trace.start(new TraceVersions("w6.3-canary", null, config.model()));
        var context = context(config, traceContext, limit);
        long started = System.nanoTime();
        var result = new SingleAgentPlanningStrategy(config.provider(), trace).execute(snapshot, context);
        Path file = directory.resolve(traceContext.id() + ".jsonl");
        var lines = Files.exists(file) ? Files.readAllLines(file) : List.<String>of();
        var events = lines.stream().map(SingleAgentTools.JSON::readTree).toList();
        var tools = events.stream().filter(event -> "tool_call".equals(event.path("type").asString()))
                .map(event -> event.path("tool").asString()).toList();
        long steps = events.stream().filter(event -> "model_call".equals(event.path("type").asString())).count();
        String stop = events.stream().filter(event -> "agent_stop".equals(event.path("type").asString()))
                .map(event -> event.path("termination").asString()).findFirst().orElse("NO_TRACE");
        log(config, "ROUND_TRIP", stop, steps, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        boolean didRead = tools.stream().anyMatch(name -> name.startsWith("read_"));
        boolean submitted = tools.contains(Tool.VALIDATE.toolName()) && tools.contains(Tool.SUBMIT.toolName());
        return result != null && result.valid() && didRead && submitted
                && result.allocations().stream().allMatch(slot -> slot.taskId() == snapshot.tasks().getFirst().id());
    }

    private static TraceRecorder trace(Path directory) {
        return new TraceRecorder(true, directory.toString(), Duration.ofDays(1));
    }

    private static PlanningExecutionContext context(Config config, TraceContext traceContext, Duration limit) {
        var now = Instant.now();
        var policy = config.provider().currentPolicy(PlanningStrategyType.SINGLE_AGENT, now,
                now.plus(limit), now.plus(limit).plusSeconds(5));
        return new PlanningExecutionContext(policy, traceContext, Clock.systemUTC());
    }

    private static Config config() {
        String provider = env("W63_NATIVE_CANARY_PROVIDER");
        String prefix = OPENAI.equals(provider) ? "OPENAI_" : "OLLAMA_";
        String endpoint = env(prefix + "BASE_URL");
        String model = env(prefix + "MODEL");
        String key = OPENAI.equals(provider) ? env("OPENAI_API_KEY") : "";
        assumeTrue(!endpoint.isBlank() && !model.isBlank(), "Provider endpoint and model are required");
        return new Config(provider, model, new PlanningProvider(provider, endpoint, model, key));
    }

    private static String env(String key) {
        String value = System.getenv(key);
        return value == null ? "" : value;
    }

    private static void log(Config config, String scenario, String outcome, long steps, long millis) {
        System.out.printf("W6.3_NATIVE %s model=%s sdk=2.0.3 scenario=%s outcome=%s steps=%d ms=%d%n",
                config.name(), config.model(), scenario, outcome, steps, millis);
    }

    private record Config(String name, String model, PlanningProvider provider) { }
}
