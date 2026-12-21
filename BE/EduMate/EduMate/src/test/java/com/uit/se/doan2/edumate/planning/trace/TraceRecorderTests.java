package com.uit.se.doan2.edumate.planning.trace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Finding;

class TraceRecorderTests {
    private static final String SUCCESS = "success";
    private static final String VERIFIER = "verifier";
    private static final String JSONL = ".jsonl";
    @TempDir Path dir;
    private TraceRecorder recorder(boolean enabled, Duration retention) {
        return new TraceRecorder(enabled, dir.toString(), retention);
    }
    @Test void writesOnlyAllowlistedMetadataAndValidLinesUnderConcurrency() throws Exception {
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        TraceContext run = recorder.start(new TraceVersions("v1", null, null));
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 40; i++) {
                executor.submit(() -> recorder.record(run, "model_call", SUCCESS,
                        Map.of("attempt", 1, "prompt", "private-value", "role", "planner")));
            }
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }
        var lines = Files.readAllLines(dir.resolve(run.id() + JSONL));
        assertEquals(40, lines.size());
        ObjectMapper mapper = new ObjectMapper();
        for (int i = 0; i < lines.size(); i++) {
            assertFalse(lines.get(i).contains("private-value"));
            var span = mapper.readTree(lines.get(i));
            assertTrue(span.get("run_id").isTextual());
            assertEquals(run.id(), span.get("run_id").asText());
            assertTrue(span.get("seq").isIntegralNumber());
            assertEquals(i + 1, span.get("seq").asInt());
            assertTrue(span.get("ts").isTextual());
            assertNotNull(Instant.parse(span.get("ts").asText()));
            assertTrue(span.get("type").isTextual());
            assertEquals("model_call", span.get("type").asText());
            assertTrue(span.has("case_id"));
            assertTrue(span.get("case_id").isNull());
            var versions = span.get("versions");
            assertTrue(versions.isObject());
            assertTrue(versions.get("prompt").isTextual());
            assertEquals("v1", versions.get("prompt").asText());
            assertTrue(versions.has("skill"));
            assertTrue(versions.get("skill").isNull());
            assertTrue(versions.has("model"));
            assertTrue(versions.get("model").isNull());
        }
        assertEquals(0, recorder.failureCount());
    }
    @Test void invalidRetentionDisablesWrites() throws Exception {
        TraceRecorder recorder = recorder(true, Duration.ZERO);
        recorder.record(recorder.start(null), VERIFIER, SUCCESS, Map.of());
        assertFalse(recorder.isEnabled());
        try (var files = Files.list(dir)) {
            assertEquals(0, files.count());
        }
    }
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void failureIsObservableWithoutThrowing(CapturedOutput output) throws Exception {
        Path nonDirectory = Files.createFile(dir.resolve("private-trace-store-path"));
        TraceRecorder recorder = new TraceRecorder(true, nonDirectory.toString(), Duration.ofHours(1));
        TraceContext run = recorder.start(null);
        recorder.record(run, VERIFIER, SUCCESS, Map.of());
        recorder.record(run, VERIFIER, SUCCESS, Map.of());

        assertEquals(1, recorder.failureCount());
        assertTrue(run.hasFailure());
        assertTrue(output.getAll().contains("traceId=" + run.id() + " seq=1 stage=check_store"
                + " failure=FileAlreadyExistsException"));
        assertFalse(output.getAll().contains("private-trace-store-path"));
    }
    @Test void expiryDeletesOnlyOldTraceFilesEvenWhenDisabled() throws Exception {
        TraceRecorder writer = recorder(true, Duration.ofHours(1));
        TraceContext run = writer.start(null);
        writer.record(run, VERIFIER, SUCCESS, Map.of());
        Path file = dir.resolve(run.id() + JSONL);
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(Duration.ofHours(2))));
        Path other = Files.writeString(dir.resolve("other.jsonl"), "keep");
        recorder(false, Duration.ofHours(1)).expire();
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(other));
    }
    @Test void refusesNonemptyUnmarkedDirectory() throws Exception {
        Files.writeString(dir.resolve("keep.txt"), "keep");
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        recorder.record(recorder.start(null), VERIFIER, SUCCESS, Map.of());
        assertEquals(1, recorder.failureCount());
        assertTrue(Files.exists(dir.resolve("keep.txt")));
    }
    @Test void evaluationCaseRequiresKnownLabel() {
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        assertThrows(IllegalArgumentException.class, () -> recorder.start(null, "user-data"));
        assertNotNull(recorder.start(null, "normal"));
    }
    @Test void correlationIsOpaqueAndIndependentAcrossRecoveryContexts() throws Exception {
        TraceRecorder firstRecorder = recorder(true, Duration.ofHours(1));
        String correlation = java.util.UUID.randomUUID().toString();
        TraceContext first = firstRecorder.startForPlanning(null, correlation);
        firstRecorder.record(first, "lifecycle", "started", Map.of("prompt", "secret"));
        TraceRecorder restarted = recorder(true, Duration.ofHours(1));
        TraceContext recovery = restarted.startForPlanning(null, correlation);
        restarted.record(recovery, "lifecycle", "completed", Map.of());
        assertFalse(first.id().equals(recovery.id()));
        var mapper = new ObjectMapper();
        for (var context : List.of(first, recovery)) {
            String line = Files.readString(dir.resolve(context.id() + JSONL));
            assertFalse(line.contains("secret"));
            var event = mapper.readTree(line);
            assertEquals(correlation, event.get("correlation_id").asText());
            assertEquals(1, event.get("seq").asInt());
        }
        TraceContext unsafe = restarted.startForPlanning(null, "user-secret");
        restarted.record(unsafe, "lifecycle", "started", Map.of());
        assertFalse(Files.readString(dir.resolve(unsafe.id() + JSONL)).contains("user-secret"));
    }
    @Test void verifierNeverWritesFindingEvidence() throws Exception {
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        TraceContext run = recorder.start(null);
        recorder.recordVerifier(run, false, List.of(new Finding("BR-PLAN-001", "UNAVAILABLE", "private-value")),
                Map.of());
        String line = Files.readString(dir.resolve(run.id() + JSONL));
        assertFalse(line.contains("private-value"));
        assertEquals("UNAVAILABLE", new ObjectMapper().readTree(line).get("failures").get(0).get("code").asText());
    }
    @Test void agentTraceKeepsAllowedToolCountersAndStopReasonOnly() throws Exception {
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        TraceContext run = recorder.start(null);
        recorder.record(run, "tool_call", SUCCESS, Map.of("tool", "validate_plan", "role", "single_agent",
                "step", 4, "steps_remaining", 8, "duration_ms", 10, "arguments", "private-arguments",
                "output", "private-result", "call_id", "private-provider-id"));
        recorder.record(run, "tool_rejected", "failed", Map.of("tool", "private-tool", "step", 5,
                "error", "private-exception"));
        recorder.record(run, "agent_stop", "failed", Map.of("termination", "POSSIBLE_LOOP"));
        var lines = Files.readAllLines(dir.resolve(run.id() + JSONL));
        String content = String.join("\n", lines);
        assertFalse(content.contains("private-"));
        var mapper = new ObjectMapper();
        assertEquals("validate_plan", mapper.readTree(lines.get(0)).path("tool").asText());
        assertEquals("single_agent", mapper.readTree(lines.get(0)).path("role").asText());
        assertEquals(8, mapper.readTree(lines.get(0)).path("steps_remaining").asInt());
        assertEquals("POSSIBLE_LOOP", mapper.readTree(lines.get(2)).path("termination").asText());
        assertEquals(0, recorder.failureCount());
    }
    @Test void independentContextsHaveIndependentSequences() throws Exception {
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        TraceContext first = recorder.start(null);
        TraceContext second = recorder.start(null);
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 20; i++) {
                executor.submit(() -> recorder.record(first, VERIFIER, SUCCESS, Map.of()));
                executor.submit(() -> recorder.record(second, VERIFIER, SUCCESS, Map.of()));
            }
            executor.shutdown();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }
        ObjectMapper mapper = new ObjectMapper();
        for (TraceContext context : List.of(first, second)) {
            var lines = Files.readAllLines(dir.resolve(context.id() + JSONL));
            assertEquals(20, lines.size());
            for (int i = 0; i < lines.size(); i++) {
                assertEquals(i + 1, mapper.readTree(lines.get(i)).get("seq").asInt());
            }
        }
        assertEquals(0, recorder.failureCount());
    }
    @Test void failedEventKeepsPreviouslyWrittenSpan() throws Exception {
        TraceRecorder recorder = recorder(true, Duration.ofHours(1));
        TraceContext run = recorder.start(null);
        recorder.record(run, VERIFIER, SUCCESS, Map.of());
        recorder.record(run, "invalid", SUCCESS, Map.of());
        assertTrue(run.hasFailure());
        assertEquals(1, Files.readAllLines(dir.resolve(run.id() + JSONL)).size());
    }
}
