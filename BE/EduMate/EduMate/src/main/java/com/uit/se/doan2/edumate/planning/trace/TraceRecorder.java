package com.uit.se.doan2.edumate.planning.trace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine.Finding;

/** Strictly allowlisted operational trace metadata. */
@Component
public class TraceRecorder {
    private static final Logger LOG = LoggerFactory.getLogger(TraceRecorder.class);
    private static final Set<String> TYPES = Set.of(
            "model_call", "transport_span", "delegation", "verifier", "lifecycle", "tool_call",
            "tool_rejected", "agent_stop", "agent_retry");
    private static final Set<String> STATUSES = Set.of(
            "started", "success", "failed", "timeout", "rejected", "completed", "skipped", "cancelled");
    private static final Set<String> NUMERIC = Set.of("attempt", "duration_ms", "tokens_in", "tokens_out",
            "queue_ms", "compute_ms", "elapsed_ms", "model_calls", "repairs", "candidates",
            "tool_calls", "delegations", "generation_attempts", "step", "steps_remaining", "order",
            "start_ns", "end_ns");
    private static final Set<String> CATEGORICAL = Set.of("role", "decision", "finding", "error", "outcome",
            "termination", "strategy", "requested_strategy", "actual_strategy", "provenance");
    private static final Set<String> VALUES = Set.of(
            "supervisor", "planner", "critic", "verifier", "profile", "planning", "review", "single_agent",
            "accepted", "rejected",
            "accepted_by_validator", "rejected_by_validator", "fallback", "valid", "invalid", "unknown",
            "error", "timeout", "provider_error", "unavailable", "retry", "completed", "started",
            "EMPTY_NATIVE_RESPONSE",
            "SUCCESS", "PARTIAL", "FALLBACK", "STALE", "FAILED", "COMPLETED", "COMPUTE_INTERRUPTED",
            "DEADLINE_EXCEEDED", "STALE_PLAN", "PLAN_INVALID", "GENERATION_FAILED", "POLICY_UNAVAILABLE",
            "COMPUTE_DEADLINE_EXCEEDED", "PROVIDER_FAILED", "COMPUTE_BUSY",
            "DETERMINISTIC", "WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT", "AI", "RULE_BASED", "BUSY",
            "BUDGET_DENIED", "DELEGATION_FAILED", "SUPERVISOR_STOPPED", "EXECUTOR_REJECTED", "DELEGATION_LIMIT",
            "RUN_CLOSED", "ROLE_LIMIT",
            "INVALID_ARGUMENTS", "ARGUMENT_LIMIT", "RESULT_LIMIT", "BASELINE_INVALID", "VALIDATION_FAILED",
            "UNKNOWN_CANDIDATE",
            "COMPUTE_DEADLINE", "PROPOSAL_LIMIT", "CALLBACK_LIMIT", "PROTOCOL_ERROR", "SUBMITTED",
            "STEP_LIMIT", "POSSIBLE_LOOP", "RESPONSE_LIMIT", "HISTORY_LIMIT", "INVALID_SNAPSHOT");
    private static final Set<String> TOOLS = Set.of(
            "read_demand", "read_capacity", "read_baseline", "validate_plan", "submit_plan", "delegate",
            "report_critique");
    private static final Set<String> FINDING_PAIRS = Set.of(
            "SNAPSHOT:DUPLICATE_TASK", "SNAPSHOT:DUPLICATE_SESSION", "SNAPSHOT:UNTRUSTED_SESSION_FLAGS",
            "BR-PLAN-008:PROTECTED_CHANGED", "BR-USER:INELIGIBLE_TASK", "BR-PLAN-004:DEADLINE",
            "BR-PLAN-003:DURATION_OR_ALIGNMENT", "TIME:DAY_OR_WEEK", "TIME:CUTOFF", "TIME:ZONE_TRANSITION",
            "BR-PLAN-001:UNAVAILABLE", "BR-PLAN-007:BREAK_OR_OVERLAP", "BR-PLAN-002:DAILY_CAP",
            "BR-PLAN-005:DEMAND_EXCEEDED", "BR-PLAN-006:PRIORITY_BELOW_FALLBACK");
    private final ObjectMapper mapper = new ObjectMapper();
    private final boolean enabled;
    private final Path directory;
    private final Duration retention;
    private final AtomicLong failures = new AtomicLong();

    public TraceRecorder(
            @Value("${edumate.planning.trace.enabled:false}") boolean enabled,
            @Value("${edumate.planning.trace.directory:./local-data/operational-traces}") String directory,
            @Value("${edumate.planning.trace.retention:PT0S}") Duration retention) {
        this.retention = retention;
        this.directory = Path.of(directory).toAbsolutePath().normalize();
        this.enabled = enabled && validRetention();
        if (enabled && !this.enabled) {
            LOG.error("Trace disabled: explicit positive retention is required");
        }
    }

    private boolean validRetention() {
        return retention != null && !retention.isNegative() && !retention.isZero();
    }

    public TraceContext start(TraceVersions versions) {
        return start(versions, null);
    }

    public TraceContext start(TraceVersions versions, String caseId) {
        if (caseId != null && !Set.of("normal", "overload", "failure").contains(caseId)) {
            throw new IllegalArgumentException("unknown evaluation case");
        }
        return new TraceContext(versions == null ? new TraceVersions(null, null, null) : versions,
                caseId, null);
    }

    /** A random per-run token joins independent execution and recovery trace files. */
    public TraceContext startForPlanning(TraceVersions versions, String correlationId) {
        String safeId = correlationId != null && correlationId.matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
                ? correlationId : null;
        return new TraceContext(versions == null ? new TraceVersions(null, null, null) : versions, null, safeId);
    }

    public void recordVerifier(TraceContext context, boolean passed, List<Finding> findings,
            Map<String, Object> metadata) {
        List<Map<String, Object>> sanitized = new ArrayList<>();
        boolean complete = findings != null;
        if (findings != null) {
            for (Finding finding : findings) {
                if (finding == null || !FINDING_PAIRS.contains(finding.rule() + ":" + finding.code())) {
                    complete = false;
                    break;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("dod", finding.rule());
                item.put("code", finding.code());
                item.put("seen", null);
                item.put("expected", null);
                sanitized.add(item);
            }
        }
        record(context, "verifier", passed ? "success" : "failed", metadata, complete ? sanitized : null);
    }

    public void record(TraceContext context, String type, String status, Map<String, Object> metadata) {
        record(context, type, status, metadata, null);
    }

    private void record(TraceContext context, String type, String status, Map<String, Object> metadata,
            List<Map<String, Object>> verifierFailures) {
        if (!enabled || context == null) {
            return;
        }
        synchronized (context) {
            if (context.failed) {
                return;
            }
            String stage = "validate_event";
            try {
                validateEvent(type, status);
                stage = "check_store";
                ensureDirectory();
                Path file = directory.resolve(context.id + ".jsonl");
                if (Files.isSymbolicLink(file)) {
                    throw new IOException("symlink");
                }
                stage = "encode_event";
                Map<String, Object> event = new LinkedHashMap<>();
                event.put("run_id", context.id);
                if (context.correlationId != null) {
                    event.put("correlation_id", context.correlationId);
                }
                event.put("seq", context.sequence + 1);
                event.put("ts", Instant.now().toString());
                event.put("type", type);
                event.put("status", status);
                event.put("case_id", context.caseId);
                Map<String, Object> versions = new LinkedHashMap<>();
                versions.put("prompt", safeVersion(context.versions.prompt()));
                versions.put("skill", safeVersion(context.versions.skill()));
                versions.put("model", safeVersion(context.versions.model()));
                event.put("versions", versions);
                addTypeFields(event, type, status, verifierFailures);
                addMetadata(event, metadata);
                String line = mapper.writeValueAsString(event) + "\n";
                stage = "write_event";
                if (context.sequence == 0) {
                    Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW,
                            StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                } else {
                    Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.APPEND,
                            LinkOption.NOFOLLOW_LINKS);
                }
                context.sequence++;
            } catch (Exception ex) {
                context.failed = true;
                failures.incrementAndGet();
                LOG.error("Operational trace persistence failed traceId={} seq={} stage={} failure={}",
                        context.id, context.sequence + 1, stage, ex.getClass().getSimpleName());
            }
        }
    }

    private static void validateEvent(String type, String status) throws IOException {
        if (!TYPES.contains(type) || !STATUSES.contains(status)) {
            throw new IOException("invalid event");
        }
    }
    private static void addTypeFields(Map<String, Object> event, String type, String status,
            List<Map<String, Object>> verifierFailures) {
        if ("model_call".equals(type)) {
            event.put("input", null);
            event.put("output", null);
            event.put("tokens_in", null);
            event.put("tokens_out", null);
            event.put("error", null);
        } else if ("verifier".equals(type)) {
            event.put("passed", "success".equals(status));
            event.put("failures", verifierFailures);
        }
    }
    private static void addMetadata(Map<String, Object> event, Map<String, Object> metadata) {
        if (metadata != null) {
            metadata.forEach((key, value) -> {
                if (NUMERIC.contains(key) && (value == null || value instanceof Integer || value instanceof Long)) {
                    event.put(key, value);
                } else if ("usage_available".equals(key) && value instanceof Boolean) {
                    event.put(key, value);
                } else if (("invocation_id".equals(key) || "parent_id".equals(key)) && value instanceof String id
                        && id.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")) {
                    event.put(key, id);
                } else if ("tool".equals(key) && value instanceof String tool && TOOLS.contains(tool)) {
                    event.put(key, tool);
                } else if (CATEGORICAL.contains(key) && value instanceof String s && VALUES.contains(s)) {
                    event.put(key, s);
                }
            });
        }
    }

    private static String safeVersion(String value) {
        return value != null && value.matches("[a-zA-Z0-9._:/-]{1,80}") ? value : null;
    }

    private synchronized void ensureDirectory() throws IOException {
        Path current = directory.getRoot();
        for (Path segment : directory) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                throw new IOException("symlink path");
            }
        }
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("invalid directory");
        }
        validateMarker();
    }

    private void validateMarker() throws IOException {
        Path marker = directory.resolve(".edumate-operational-trace-store");
        if (!Files.exists(marker, LinkOption.NOFOLLOW_LINKS)) {
            try (var entries = Files.list(directory)) {
                if (entries.findAny().isPresent()) {
                    throw new IOException("trace directory is not empty");
                }
            }
            Files.writeString(marker, "edumate operational trace store v1", StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        }
        if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("invalid trace store marker");
        }
        try (var channel = Files.newByteChannel(marker, Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS))) {
            var data = java.nio.ByteBuffer.allocate(64);
            channel.read(data);
            data.flip();
            if (!StandardCharsets.UTF_8.decode(data).toString().equals("edumate operational trace store v1")) {
                throw new IOException("invalid trace store marker");
            }
        }
    }

    public long failureCount() {
        return failures.get();
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Invoked hourly where the planning worker enables scheduling, even after tracing is disabled. */
    @Scheduled(fixedDelayString = "${edumate.planning.trace.expiry-interval-ms:3600000}",
            scheduler = "traceExpiryScheduler")
    public void expire() {
        if (!validRetention() || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            ensureDirectory();
            Instant cutoff = Instant.now().minus(retention);
            try (var files = Files.list(directory)) {
                files.filter(p -> p.getFileName().toString().matches(
                        "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\\.jsonl"))
                        .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .forEach(p -> {
                            try {
                                if (Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS)
                                        .toInstant().isBefore(cutoff)) {
                                    Files.delete(p);
                                }
                            } catch (IOException ex) {
                                failures.incrementAndGet();
                                LOG.error("Operational trace expiry failed");
                            }
                        });
            }
        } catch (Exception ex) {
            failures.incrementAndGet();
            LOG.error("Operational trace expiry failed");
        }
    }
}
