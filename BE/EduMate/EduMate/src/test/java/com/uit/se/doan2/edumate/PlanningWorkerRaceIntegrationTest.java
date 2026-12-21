package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunTerminal;
import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.provider.PlanningStrategy;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorker;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.profile.repository.StudentProfileRepository;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class PlanningWorkerRaceIntegrationTest {
    private static final String FAILED = "FAILED";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String REVISION_COUNT = "select count(*) from plan_revision where owner_id=?";
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    @Autowired JdbcTemplate jdbc;
    @Autowired PlanningRunService service;
    @Autowired PlanningCommandService commands;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningRunRepository repository;
    @Autowired StudentProfileRepository profiles;
    @Autowired PlanningProvider provider;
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
    void expiryRacesPublicationAndFailureWithOneTerminalWinner() throws Exception {
        for (boolean publish : new boolean[] {true, false}) {
            long owner = owner();
            long run = service.create(owner, WEEK, "expiry-race").runId();
            var claim = worker.claim();
            var captured = worker.capture(claim);
            var result = PlanningEngine.generate(captured.inputs().snapshot());
            var expiry = new PlanningRunTerminal(FAILED, "DEADLINE_EXCEEDED", null, null,
                    null, null, null, null, null, null, null, null, null, null, false);
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            try (var executor = Executors.newFixedThreadPool(2)) {
                var first = executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("race start timed out");
                    }
                    return tx.execute(status -> repository.expireOne(run, expiry, NOW.plusSeconds(60)));
                });
                var second = executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("race start timed out");
                    }
                    try {
                        if (publish) {
                            worker.publish(claim, captured,
                                    new PlanningProvider.Result(result.allocations(), RULE_BASED));
                        } else {
                            worker.fail(claim, "GENERATION_FAILED", null, null);
                        }
                    } catch (IllegalStateException lostClaim) {
                        // Publication must roll back when expiry wins the claim CAS.
                        return false;
                    }
                    return true;
                });
                assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
                start.countDown();
                int expiryWon = first.get(15, TimeUnit.SECONDS);
                second.get(15, TimeUnit.SECONDS);
                String status = service.get(owner, run).status();
                assertThat(status).isEqualTo(expiryWon == 1 ? FAILED : publish ? "SUCCEEDED" : FAILED);
                String error = jdbc.queryForObject("select error_code from planning_run where id=?", String.class, run);
                assertThat(error).isEqualTo(expiryWon == 1 ? "DEADLINE_EXCEEDED"
                        : publish ? null : "GENERATION_FAILED");
                assertThat(jdbc.queryForObject(REVISION_COUNT,
                        Long.class, owner))
                        .isEqualTo(expiryWon == 0 && publish ? 1 : 0);
            }
        }
    }

    @Test
    void concurrentIdempotencyReplayReturnsSingleQueuedRun() throws Exception {
        long owner = owner();
        var created = service.create(owner, WEEK, "concurrent-replay");
        var multiAgentReplay = new PlanningRunService(
                repository, profiles, clock, provider, PlanningStrategyType.MULTI_AGENT);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> concurrentCreate(ready, start, multiAgentReplay, owner));
            var second = executor.submit(() -> concurrentCreate(ready, start, multiAgentReplay, owner));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var one = first.get(20, TimeUnit.SECONDS);
            var two = second.get(20, TimeUnit.SECONDS);

            assertThat(one.runId()).isEqualTo(created.runId()).isEqualTo(two.runId());
            assertThat(one.status()).isEqualTo("QUEUED");
            assertThat(two.status()).isEqualTo("QUEUED");
            assertThat(jdbc.queryForObject("select count(*) from planning_run where owner_id=? and "
                    + "idempotency_key=?", Long.class, owner, "concurrent-replay")).isEqualTo(1L);
        }
    }

    private PlanningRunService.View concurrentCreate(CountDownLatch ready, CountDownLatch start,
            PlanningRunService replayService, long owner) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("replay race start timed out");
        }
        return tx.execute(status -> replayService.create(owner, WEEK, "concurrent-replay"));
    }

    @Test
    void watchdogExpiresAnotherRunWhileWorkerIsBlocked() throws Exception {
        long firstOwner = owner();
        service.create(firstOwner, WEEK, "blocked-worker");
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var expired = new CountDownLatch(1);
        var provider = mock(PlanningProvider.class);
        var strategy = mock(PlanningStrategy.class);
        when(provider.policyAvailable(any())).thenReturn(true);
        when(strategy.type()).thenReturn(PlanningStrategyType.WORKFLOW);
        when(strategy.execute(any(), any())).thenAnswer(call -> {
            entered.countDown();
            if (!release.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("worker release timed out");
            }
            return PlanningEngine.generate(call.getArgument(0));
        });
        var execution = new PlanningWorker(worker, provider, clock, java.util.List.of(strategy),
                mock(TraceRecorder.class));
        var watchdog = new ThreadPoolTaskScheduler();
        watchdog.setPoolSize(1);
        watchdog.initialize();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var blocked = executor.submit(execution::poll);
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
            long secondOwner = owner();
            long queued = service.create(secondOwner, WEEK, "watchdog-queued").runId();
            when(clock.instant()).thenReturn(NOW.plusSeconds(60));
            watchdog.schedule(() -> {
                try {
                    execution.expireDueRuns();
                } finally {
                    expired.countDown();
                }
            }, Instant.now());
            assertThat(expired.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(service.get(secondOwner, queued).status()).isEqualTo(FAILED);
            assertThat(blocked.isDone()).isFalse();
            release.countDown();
            blocked.get(15, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            watchdog.shutdown();
            execution.shutdown();
        }
    }

    @Test
    void profileLockPastDeadlineRollsBackReplacementAndKeepsPreviousDraft() throws Exception {
        assertLockPastDeadlineRollsBack(false);
    }

    @Test
    void terminalLockPastDeadlineRollsBackReplacementAndKeepsPreviousDraft() throws Exception {
        assertLockPastDeadlineRollsBack(true);
    }

    private void assertLockPastDeadlineRollsBack(boolean lockRun) throws Exception {
        long owner = owner();
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Simulated course");
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                        + " values(?,?,?,'OTHER',?,120,120,30)",
                owner, course, "Simulated task", Timestamp.from(NOW.plusSeconds(86400 * 10)));
        long firstRun = service.create(owner, WEEK, "prior-draft").runId();
        var first = worker.claim();
        var firstCapture = worker.capture(first);
        var firstResult = PlanningEngine.generate(firstCapture.inputs().snapshot());
        worker.publish(first, firstCapture, new PlanningProvider.Result(firstResult.allocations(), RULE_BASED));
        assertThat(service.get(owner, firstRun).status()).isEqualTo("SUCCEEDED");
        Long planId = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        Long active = jdbc.queryForObject("select draft_revision_id from weekly_study_plan where owner_id=?",
                Long.class, owner);
        commands.apply(owner, planId, active, "\"input-0\"", "apply-before-expiry");
        service.create(owner, WEEK, "prior-replacement");
        var draftClaim = worker.claim();
        var draftCapture = worker.capture(draftClaim);
        var draftResult = PlanningEngine.generate(draftCapture.inputs().snapshot());
        worker.publish(draftClaim, draftCapture, new PlanningProvider.Result(draftResult.allocations(), RULE_BASED));
        Long priorDraft = jdbc.queryForObject("select draft_revision_id from weekly_study_plan where owner_id=?",
                Long.class, owner);
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT,
                Long.class, owner);
        long sessionsBefore = jdbc.queryForObject("select count(*) from plan_session where owner_id=?",
                Long.class, owner);
        long warningsBefore = jdbc.queryForObject("select count(*) from plan_warning where owner_id=?",
                Long.class, owner);
        long run = service.create(owner, WEEK, "blocked-publish").runId();
        var claim = worker.claim();
        var capture = worker.capture(claim);
        var result = PlanningEngine.generate(capture.inputs().snapshot());
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var holder = executor.submit(() -> tx.executeWithoutResult(status -> {
                if (lockRun) {
                    jdbc.queryForObject("select id from planning_run where id=? for update", Long.class, run);
                } else {
                    jdbc.queryForObject("select user_id from student_profile where user_id=? for update",
                            Long.class, owner);
                }
                locked.countDown();
                try {
                    if (!release.await(15, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("lock release timed out");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var publishing = executor.submit(() -> worker.publish(claim, capture,
                    new PlanningProvider.Result(result.allocations(), RULE_BASED)));
            try {
                long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                boolean waiting = false;
                while (System.nanoTime() < until && !waiting) {
                    waiting = jdbc.queryForObject("select count(*) from performance_schema.data_lock_waits",
                            Long.class) > 0;
                    if (!waiting) {
                        java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
                    }
                }
                assertThat(waiting).isTrue();
                when(clock.instant()).thenReturn(NOW.plusSeconds(61));
            } finally {
                release.countDown();
            }
            holder.get(15, TimeUnit.SECONDS);
            assertThatThrownBy(() -> publishing.get(15, TimeUnit.SECONDS))
                    .isInstanceOf(java.util.concurrent.ExecutionException.class);
        }
        worker.expireDueRuns();
        assertThat(service.get(owner, run).status()).isEqualTo(FAILED);
        assertThat(jdbc.queryForObject("select draft_revision_id from weekly_study_plan where owner_id=?",
                Long.class, owner)).isEqualTo(priorDraft);
        assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where owner_id=?",
                Long.class, owner)).isEqualTo(active);
        assertThat(jdbc.queryForObject("select state from plan_revision where id=?", String.class, active))
                .isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner))
                .isEqualTo(revisionsBefore);
        assertThat(jdbc.queryForObject("select count(*) from plan_session where owner_id=?", Long.class, owner))
                .isEqualTo(sessionsBefore);
        assertThat(jdbc.queryForObject("select count(*) from plan_warning where owner_id=?", Long.class, owner))
                .isEqualTo(warningsBefore);
    }

    @Test
    void watchdogExpiresQueuedAndRunningAndLateCompletionCannotWin() {
        long firstOwner = owner();
        long running = service.create(firstOwner, WEEK, "running-expiry").runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var result = PlanningEngine.generate(captured.inputs().snapshot());
        long secondOwner = owner();
        long queued = service.create(secondOwner, WEEK, "queued-expiry").runId();
        when(clock.instant()).thenReturn(NOW.plusSeconds(60));
        worker.expireDueRuns();
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        worker.fail(claim, "GENERATION_FAILED", null, null);
        assertThat(service.get(firstOwner, running).status()).isEqualTo(FAILED);
        assertThat(service.get(secondOwner, queued).status()).isEqualTo(FAILED);
        assertThat(jdbc.queryForObject("select error_code from planning_run where id=?", String.class, running))
                .isEqualTo("DEADLINE_EXCEEDED");
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, firstOwner))
                .isZero();
    }

    @Test
    void competingCasOnSameRowHasOneWinnerAndOnePublication() throws Exception {
        long owner = owner();
        long run = service.create(owner, WEEK, "race").runId();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var winner = new java.util.concurrent.atomic.AtomicReference<PlanningWorkerTransactions.Claim>();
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
                    winner.set(claim);
                    var captured = worker.capture(claim);
                    var result = PlanningEngine.generate(captured.inputs().snapshot());
                    worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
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
        var revision = service.get(owner, run).revisionId();
        when(clock.instant()).thenReturn(NOW.plusSeconds(61));
        worker.expireDueRuns();
        worker.fail(winner.get(), "GENERATION_FAILED", null, null);
        assertThat(service.get(owner, run).status()).isEqualTo("SUCCEEDED");
        assertThat(service.get(owner, run).revisionId()).isEqualTo(revision);
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner))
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
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        assertThat(service.get(owner, run).status()).isEqualTo("STALE");
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner))
                .isZero();
        long lateRun = service.create(owner, WEEK, "late").runId();
        var late = worker.claim();
        assertThat(late.id()).isEqualTo(lateRun);
        var lateCapture = worker.capture(late);
        var lateResult = PlanningEngine.generate(lateCapture.inputs().snapshot());
        when(clock.instant()).thenReturn(NOW.plusSeconds(61));
        worker.publish(late, lateCapture, new PlanningProvider.Result(lateResult.allocations(), RULE_BASED));
        assertThat(service.get(owner, lateRun).status()).isEqualTo(FAILED);
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner))
                .isZero();
    }
}
