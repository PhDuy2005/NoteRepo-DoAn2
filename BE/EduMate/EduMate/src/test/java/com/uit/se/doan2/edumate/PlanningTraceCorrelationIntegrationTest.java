package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class PlanningTraceCorrelationIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    @TempDir Path directory;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlanningRunService runs;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired TraceRecorder defaultRecorder;
    @MockitoBean Clock clock;

    @org.junit.jupiter.api.AfterEach
    void restoreRecorder() {
        worker.setTraceRecorder(defaultRecorder);
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_test_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "planning-test-password-123");
    }

    private long owner() {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        var stamp = java.sql.Timestamp.from(NOW);
        jdbc.update("update planning_run set status='FAILED' where status in ('QUEUED','RUNNING')");
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                + " values(?,?,true,0,?,?)", "trace-" + UUID.randomUUID(), "test", stamp, stamp);
        long id = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,"
                + "max_daily_minutes,preferred_period,input_version,created_at,updated_at)"
                + " values(?,?,'UTC',60,240,'MORNING',0,?,?)", id, "Simulated", stamp, stamp);
        GenerateTaskFixture.seed(jdbc, id, NOW.plusSeconds(864000));
        return id;
    }

    private TraceRecorder recorder(boolean enabled, Path path) {
        return new TraceRecorder(enabled, path.toString(), Duration.ofHours(1));
    }

    @Test
    void restartExpiryAndNeverClaimedExpiryUseStoredOpaqueTokens() throws Exception {
        long owner = owner();
        long running = runs.create(owner, WEEK, "running").runId();
        var claim = worker.claim();
        var initial = recorder(true, directory);
        var context = initial.startForPlanning(null, claim.traceCorrelationId());
        initial.record(context, "lifecycle", "started", java.util.Map.of());
        long other = runs.create(owner, WEEK.plusWeeks(1), "queued").runId();
        String queuedId = jdbc.queryForObject("select trace_correlation_id from planning_run where id=?",
                String.class, other);
        assertThat(queuedId).isNotEqualTo(claim.traceCorrelationId());
        var written = new java.util.concurrent.CountDownLatch(2);
        worker.setTraceRecorder(new TraceRecorder(true, directory.toString(), Duration.ofHours(1)) {
            @Override public void record(com.uit.se.doan2.edumate.planning.trace.TraceContext traceContext,
                    String type, String status, java.util.Map<String, Object> metadata) {
                super.record(traceContext, type, status, metadata);
                written.countDown();
            }
        });
        when(clock.instant()).thenReturn(NOW.plusSeconds(60));
        worker.expireDueRuns();
        assertThat(written.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        assertThat(runs.get(owner, running).status()).isEqualTo("FAILED");
        assertThat(runs.get(owner, other).status()).isEqualTo("FAILED");
        var mapper = new ObjectMapper();
        try (var files = Files.list(directory)) {
            var ids = files.filter(p -> p.toString().endsWith(".jsonl")).map(p -> {
                try {
                    return mapper.readTree(Files.readString(p)).get("correlation_id").asText();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }).toList();
            assertThat(ids).containsExactlyInAnyOrder(claim.traceCorrelationId(), claim.traceCorrelationId(), queuedId);
        }
    }

    @Test
    void successfulCommitCorrelatesAndSurvivesDisabledOrFailedTracing() throws Exception {
        for (int mode = 0; mode < 3; mode++) {
            long owner = owner();
            long run = runs.create(owner, WEEK, "success").runId();
            var claim = worker.claim();
            var capture = worker.capture(claim);
            var result = PlanningEngine.generate(capture.inputs().snapshot());
            Path path = mode == 1 ? Files.createFile(directory.resolve("not-a-directory"))
                    : directory.resolve("trace-" + mode);
            var trace = recorder(mode != 0, path);
            worker.setTraceRecorder(trace);
            var context = trace.startForPlanning(null, claim.traceCorrelationId());
            worker.publish(claim, capture, new PlanningProvider.Result(result.allocations(), "RULE_BASED"),
                    context, null);
            assertThat(runs.get(owner, run).status()).isEqualTo("SUCCEEDED");
            assertThat(trace.failureCount()).isEqualTo(mode == 1 ? 1 : 0);
            if (mode == 2) {
                var lines = Files.readAllLines(path.resolve(context.id() + ".jsonl"));
                assertThat(lines).isNotEmpty();
                for (String line : lines) {
                    assertThat(new ObjectMapper().readTree(line).get("correlation_id").asText())
                            .isEqualTo(claim.traceCorrelationId());
                }
            }
        }
    }

    @Test
    void blockedTraceWriterDoesNotBlockFollowingExpiry() throws Exception {
        long owner = owner();
        long first = runs.create(owner, WEEK, "first").runId();
        long second = runs.create(owner, WEEK.plusWeeks(1), "second").runId();
        jdbc.update("update planning_run set deadline_at=? where id=?",
                java.sql.Timestamp.from(NOW.plusSeconds(120)), second);
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var finished = new java.util.concurrent.CountDownLatch(2);
        worker.setTraceRecorder(new TraceRecorder(true, directory.toString(), Duration.ofHours(1)) {
            @Override public void record(com.uit.se.doan2.edumate.planning.trace.TraceContext traceContext,
                    String type, String status, java.util.Map<String, Object> metadata) {
                entered.countDown();
                try {
                    release.await(10, java.util.concurrent.TimeUnit.SECONDS);
                    super.record(traceContext, type, status, metadata);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    finished.countDown();
                }
            }
        });
        try {
            when(clock.instant()).thenReturn(NOW.plusSeconds(60));
            worker.expireDueRuns();
            assertThat(entered.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            when(clock.instant()).thenReturn(NOW.plusSeconds(120));
            try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
                executor.submit(worker::expireDueRuns).get(5, java.util.concurrent.TimeUnit.SECONDS);
            }
            assertThat(runs.get(owner, first).status()).isEqualTo("FAILED");
            assertThat(runs.get(owner, second).status()).isEqualTo("FAILED");
        } finally {
            release.countDown();
            assertThat(finished.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        }
    }
}
