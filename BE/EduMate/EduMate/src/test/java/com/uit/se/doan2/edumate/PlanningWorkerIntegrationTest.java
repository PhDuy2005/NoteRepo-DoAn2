package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningWorkerIntegrationTest {
    private static final String INSERT_INTO = "insert into";
    private static final String RUN_TERMINAL = "select terminal_json from planning_run where id=?";
    private static final String FALLBACK = "FALLBACK";
    private static final String RULE_BASED = "RULE_BASED";

    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired PlanningRunService runs;
    @Autowired PlanningQueryService queries;
    @Autowired PlanningWorkerTransactions worker;
    @MockitoBean Clock clock;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        r.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        r.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_test_admin_disabled");
        r.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "planning-test-password-123");
    }

    @org.junit.jupiter.api.BeforeEach
    void isolateQueueWithinRolledBackTestTransaction() {
        jdbc.update("update planning_run set status='FAILED' where status in ('QUEUED','RUNNING')");
        entityManager.clear();
    }

    @Test
    void publishesOneDraftAndRejectsLateWorker() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        var stamp = java.sql.Timestamp.from(now);
        jdbc.update(
                INSERT_INTO
                    + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                    + " values(?,?,true,0,?,?)",
                "w6-" + UUID.randomUUID(),
                "test",
                stamp,
                stamp);
        long owner = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(
                INSERT_INTO
                    + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                    + " values(?,?,'UTC',60,240,'MORNING',0,?,?)",
                owner,
                "Test",
                stamp,
                stamp);
        jdbc.update(
                "insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Course");
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(
                INSERT_INTO
                    + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                    + " values(?,?,?,'OTHER',?,120,120,30)",
                owner,
                course,
                "Task",
                java.sql.Timestamp.from(now.plusSeconds(86400 * 10)));
        LocalDate week = LocalDate.of(2026, 12, 14);
        var created = runs.create(owner, week, "test-key");
        assertThat(runs.create(owner, week, "test-key").runId()).isEqualTo(created.runId());
        var claim = worker.claim();
        assertThat(claim).isNotNull();
        var capture = worker.capture(claim);
        var fallback = PlanningEngine.generate(capture.inputs().snapshot());
        assertThat(fallback.valid()).isTrue();
        assertThat(fallback.allocations()).isNotEmpty();
        var terminal = new PlanningRunTerminal(
                FALLBACK, "PROVIDER_FAILED", PlanningStrategyType.DETERMINISTIC,
                RULE_BASED, 1L, 2L, 3L, 1, 0, 0, null, null, 0, 0, true);
        worker.publish(claim, capture, new PlanningProvider.Result(fallback.allocations(), RULE_BASED),
                null, terminal);
        entityManager.flush();
        entityManager.clear();
        var result = runs.get(owner, created.runId());
        assertThat(result.status()).isEqualTo("SUCCEEDED");
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, created.runId()))
                .contains(FALLBACK, "PROVIDER_FAILED");
        var plan = (PlanningQueryService.Week) queries.week(owner, week).body();
        var revision = (PlanningQueryService.Revision)
                queries.revision(owner, plan.planId(), result.revisionId()).body();
        assertThat(revision.summary().path("executionOutcome").asString()).isEqualTo(FALLBACK);
        assertThat(revision.sessions()).isNotEmpty().allSatisfy(session -> {
            var reason = session.reasonFacts();
            assertThat(reason.path("code").asString()).isEqualTo("AVAILABLE_BEFORE_DEADLINE");
            assertThat(reason.path("durationMinutes").asInt())
                    .isEqualTo(Math.toIntExact(Duration.between(session.startAt(), session.endAt()).toMinutes()));
            assertThat(reason.path("deadlineAt").asString()).isEqualTo(now.plusSeconds(86400 * 10).toString());
            assertThat(reason.path("text").asString()).contains("kết thúc kịp hạn nộp");
        });
        worker.publish(
                claim, capture, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from plan_revision where owner_id=?",
                                Long.class,
                                owner))
                .isEqualTo(1);
    }

    @Test
    void expiredLeaseCannotPublishOrReclaim() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        long owner = createProfile(now);
        var created = runs.create(owner, LocalDate.of(2026, 12, 14), "stale-key");
        var oldClaim = worker.claim();
        var leaseUntil = jdbc.queryForObject(
                "select lease_until from planning_run where id=?", java.sql.Timestamp.class, oldClaim.id());
        assertThat(leaseUntil.toInstant()).isEqualTo(now.plusSeconds(60));
        var oldCapture = worker.capture(oldClaim);
        var fallback = PlanningEngine.generate(oldCapture.inputs().snapshot());
        when(clock.instant()).thenReturn(leaseUntil.toInstant().plusSeconds(1));
        entityManager.flush();
        entityManager.clear();
        var recovered = worker.claim();
        assertThat(recovered).isNull();
        assertThat(oldClaim.id()).isEqualTo(created.runId());
        worker.publish(
                oldClaim,
                oldCapture,
                new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        entityManager.flush();
        entityManager.clear();
        assertThat(runs.get(owner, created.runId()).status()).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, created.runId()))
                .contains("DEADLINE_EXCEEDED");
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from plan_revision where owner_id=?",
                                Long.class,
                                owner))
                .isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUCCESS", "PARTIAL", FALLBACK})
    void concurrentInputEditDiscardsEveryPublicationOutcome(String outcome) {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        long owner = createProfile(now);
        var created = runs.create(owner, LocalDate.of(2026, 12, 14), "stale-" + outcome);
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var valid = PlanningEngine.generate(captured.inputs().snapshot());
        boolean fallback = FALLBACK.equals(outcome);
        String provenance = fallback ? RULE_BASED : "AI";
        var actual = fallback ? PlanningStrategyType.DETERMINISTIC : PlanningStrategyType.WORKFLOW;
        var terminal = new PlanningRunTerminal(outcome, "COMPLETED", actual, provenance,
                0L, 0L, 0L, 1, 0, 1, 2L, 3L, 0, 0, true);
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        entityManager.clear();
        worker.publish(claim, captured, new PlanningProvider.Result(valid.allocations(), provenance), null, terminal);
        entityManager.clear();
        var result = runs.get(owner, created.runId());
        assertThat(result.status()).isEqualTo("STALE");
        assertThat(result.revisionId()).isNull();
        assertThat(jdbc.queryForObject(RUN_TERMINAL, String.class, created.runId()))
                .contains("STALE_PLAN", actual.name());
    }

    private long createProfile(Instant now) {
        var stamp = java.sql.Timestamp.from(now);
        jdbc.update(INSERT_INTO + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                + " values(?,?,true,0,?,?)", "w62-" + UUID.randomUUID(), "test", stamp, stamp);
        long owner = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(INSERT_INTO + " student_profile(user_id,full_name,zone_id,target_session_minutes,"
                + "max_daily_minutes,preferred_period,input_version,created_at,updated_at)"
                + " values(?,?,'UTC',60,240,'MORNING',0,?,?)", owner, "Test", stamp, stamp);
        return owner;
    }
}
