package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class PlanningWorkerRaceIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    @Autowired JdbcTemplate jdbc;
    @Autowired PlanningRunService service;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningRunRepository repository;
    @Autowired TransactionTemplate tx;
    @MockitoBean Clock clock;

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
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        var stamp = Timestamp.from(NOW);
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                + " values(?,?,true,0,?,?)", "race-" + UUID.randomUUID(), "test", stamp, stamp);
        long id = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,"
                + "max_daily_minutes,preferred_period,input_version,created_at,updated_at)"
                + " values(?,?,'UTC',60,240,'MORNING',0,?,?)", id, "Simulated", stamp, stamp);
        return id;
    }

    @Test
    void competingCasOnSameRowHasOneWinnerAndOnePublication() throws Exception {
        long owner = owner();
        long run = service.create(owner, WEEK, "race").runId();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> contender = () -> {
                String token = UUID.randomUUID().toString();
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("claim barrier timed out");
                }
                int won = tx.execute(status -> repository.claim(run, token, NOW.plusSeconds(20), NOW));
                if (won == 1) {
                    var claim = new PlanningWorkerTransactions.Claim(run, owner, WEEK, token, NOW.plusSeconds(60));
                    var captured = worker.capture(claim);
                    var result = PlanningEngine.generate(captured.inputs().snapshot());
                    worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), "RULE_BASED"));
                }
                return won;
            };
            var first = executor.submit(contender);
            var second = executor.submit(contender);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(30, TimeUnit.SECONDS) + second.get(30, TimeUnit.SECONDS)).isEqualTo(1);
        }
        assertThat(service.get(owner, run).status()).isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where owner_id=?", Long.class, owner))
                .isEqualTo(1);
    }

    @Test
    void editAfterCaptureAndLateClaimCannotPublish() {
        long owner = owner();
        long run = service.create(owner, WEEK, "stale").runId();
        var claim = worker.claim();
        assertThat(claim.id()).isEqualTo(run);
        var captured = worker.capture(claim);
        var result = PlanningEngine.generate(captured.inputs().snapshot());
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), "RULE_BASED"));
        assertThat(service.get(owner, run).status()).isEqualTo("STALE");
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where owner_id=?", Long.class, owner))
                .isZero();
        long lateRun = service.create(owner, WEEK, "late").runId();
        var late = worker.claim();
        assertThat(late.id()).isEqualTo(lateRun);
        var lateCapture = worker.capture(late);
        var lateResult = PlanningEngine.generate(lateCapture.inputs().snapshot());
        when(clock.instant()).thenReturn(NOW.plusSeconds(21));
        worker.publish(late, lateCapture, new PlanningProvider.Result(lateResult.allocations(), "RULE_BASED"));
        assertThat(service.get(owner, lateRun).status()).isEqualTo("RUNNING");
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where owner_id=?", Long.class, owner))
                .isZero();
    }
}
