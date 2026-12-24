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

import org.junit.jupiter.api.BeforeEach;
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
    private static final String TASK_MINUTES_COLUMNS = "estimated_minutes,remaining_minutes,importance_tenths)";
    private static final String INPUT_VERSION_QUERY = "select input_version from student_profile where user_id=?";
    private static final String LAST_INSERT_ID = "select last_insert_id()";
    private static final String LOGICAL_SESSION_ID = "logical_session_id";
    private static final String DEADLINE_EXCEEDED = "DEADLINE_EXCEEDED";
    private static final String INPUT_PREFIX = "\"input-";
    private static final String SUCCEEDED = "SUCCEEDED";
    private static final String CHANGED = "CHANGED";
    private static final String REPLAN = "REPLAN";
    private static final String INSERT_TASK = "insert into academic_task(owner_id,course_id,title,type,deadline_at,";
    private static final String FAILED = "FAILED";
    private static final String STALE = "STALE";
    private static final String FROM_RUN = "from planning_run where id=?";
    private static final String BUMP_INPUT =
            "update student_profile set input_version=input_version+1 where user_id=?";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String REVISION_COUNT = "select count(*) from plan_revision where owner_id=?";
    private static final String DRAFT_BY_PLAN = "select draft_revision_id from weekly_study_plan where id=?";
    private static final String ACTIVE_BY_PLAN = "select active_revision_id from weekly_study_plan where id=?";
    private static final String EXPAND_DEMAND =
            "update academic_task set estimated_minutes=5000,remaining_minutes=5000 where owner_id=?";
    static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    @Autowired JdbcTemplate jdbc;
    @Autowired PlanningRunService service;
    @Autowired PlanningCommandService commands;
    @Autowired com.uit.se.doan2.edumate.planning.service.PlanningQueryService queries;
    @Autowired com.uit.se.doan2.edumate.planning.service.PlanningSnapshotService snapshots;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningRunRepository repository;
    @Autowired com.uit.se.doan2.edumate.planning.repository.WeeklyStudyPlanRepository plans;
    @Autowired StudentProfileRepository profiles;
    @Autowired PlanningProvider provider;
    @Autowired TransactionTemplate tx;
    @Autowired com.uit.se.doan2.edumate.availability.service.AvailabilityService availability;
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

    @BeforeEach
    void isolateWorkerQueue() {
        // The datasource initializer only allows an isolated local test schema.
        // Each test owns its queue state; earlier cases may intentionally leave runs pending.
        jdbc.update("update planning_run set status='STALE',error_code='TEST_FIXTURE_RESET',"
                + "claim_token=null,lease_until=null where status in ('QUEUED','RUNNING')");
    }

    long owner() {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        var stamp = Timestamp.from(NOW);
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                + " values(?,?,true,0,?,?)", "race-" + UUID.randomUUID(), "test", stamp, stamp);
        long id = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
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
            var expiry = new PlanningRunTerminal(FAILED, DEADLINE_EXCEEDED, null, null,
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
                assertThat(status).isEqualTo(expiryWon == 1 ? FAILED : publish ? SUCCEEDED : FAILED);
                String error = jdbc.queryForObject("select error_code from planning_run where id=?", String.class, run);
                assertThat(error).isEqualTo(expiryWon == 1 ? DEADLINE_EXCEEDED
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
        } finally {
            // This test deliberately leaves the run queued; retire only its own fixture before the next test.
            jdbc.update("update planning_run set status='FAILED',error_code='TEST_CLEANUP' "
                    + "where id=? and owner_id=? and status='QUEUED'", created.runId(), owner);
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
        long course = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update(INSERT_TASK
                        + TASK_MINUTES_COLUMNS
                        + " values(?,?,?,'OTHER',?,120,120,30)",
                owner, course, "Simulated task", Timestamp.from(NOW.plusSeconds(86400 * 10)));
        long firstRun = service.create(owner, WEEK, "prior-draft").runId();
        var first = worker.claim();
        var firstCapture = worker.capture(first);
        var firstResult = PlanningEngine.generate(firstCapture.inputs().snapshot());
        worker.publish(first, firstCapture, new PlanningProvider.Result(firstResult.allocations(), RULE_BASED));
        assertThat(service.get(owner, firstRun).status()).isEqualTo(SUCCEEDED);
        // Keep this a GENERATE-only scenario: W9 requires REPLAN once a revision is active.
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
                Long.class, owner)).isNull();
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
                .isEqualTo(DEADLINE_EXCEEDED);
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
        assertThat(service.get(owner, run).status()).isEqualTo(SUCCEEDED);
        var revision = service.get(owner, run).revisionId();
        when(clock.instant()).thenReturn(NOW.plusSeconds(61));
        worker.expireDueRuns();
        worker.fail(winner.get(), "GENERATION_FAILED", null, null);
        assertThat(service.get(owner, run).status()).isEqualTo(SUCCEEDED);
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
        jdbc.update(BUMP_INPUT, owner);
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        assertThat(service.get(owner, run).status()).isEqualTo(STALE);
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

    long setupActiveForReplan(long owner) {
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Simulated course");
        long course = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update(INSERT_TASK
                        + TASK_MINUTES_COLUMNS
                        + " values(?,?,?,'OTHER',?,120,120,30)",
                owner, course, "Simulated task", Timestamp.from(NOW.plusSeconds(86400 * 10)));
        service.create(owner, WEEK, "initial");
        var claim = worker.claim();
        var capture = worker.capture(claim);
        var candidate = PlanningEngine.generate(capture.inputs().snapshot());
        worker.publish(claim, capture, new PlanningProvider.Result(candidate.allocations(), RULE_BASED));
        Long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        Long revision = jdbc.queryForObject("select draft_revision_id from weekly_study_plan where owner_id=?",
                Long.class, owner);
        commands.apply(owner, plan, revision, "\"input-0\"", "initial-apply");
        return plan;
    }

    @Test
    void queuedGenerateBecomesStaleWhenDraftIsAppliedBeforeCapture() {
        long owner = owner();
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Simulated course");
        long course = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update(INSERT_TASK
                        + TASK_MINUTES_COLUMNS
                        + " values(?,?,?,'OTHER',?,120,120,30)",
                owner, course, "Simulated task", Timestamp.from(NOW.plusSeconds(86400 * 10)));
        service.create(owner, WEEK, "first-generate");
        var first = worker.claim();
        var captured = worker.capture(first);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(first, captured, new PlanningProvider.Result(candidate.allocations(), RULE_BASED));
        long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long draft = jdbc.queryForObject(DRAFT_BY_PLAN,
                Long.class, plan);
        long queued = service.create(owner, WEEK, "queued-before-apply").runId();
        commands.apply(owner, plan, draft, "\"input-0\"", "apply-before-capture");
        var claim = worker.claim();
        assertThat(claim.id()).isEqualTo(queued);
        assertThat(worker.capture(claim)).isNull();
        assertThat(service.get(owner, queued).status()).isEqualTo(STALE);
        assertThat(service.get(owner, queued).errorCode()).isEqualTo("REPLAN_REQUIRED");
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN,
                Long.class, plan)).isEqualTo(draft);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN,
                Long.class, plan)).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(1);
    }

    @Test
    void activeAfterCaptureBlocksGeneratePublishAndCrossModeLane() throws Exception {
        long owner = owner();
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Simulated course");
        long course = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update(INSERT_TASK + TASK_MINUTES_COLUMNS
                + " values(?,?,?,'OTHER',?,120,120,30)", owner, course, "Simulated task",
                Timestamp.from(NOW.plusSeconds(86400 * 10)));
        service.create(owner, WEEK, "first-generate");
        var first = worker.claim();
        var firstCapture = worker.capture(first);
        var firstCandidate = PlanningEngine.generate(firstCapture.inputs().snapshot());
        worker.publish(first, firstCapture, new PlanningProvider.Result(firstCandidate.allocations(), RULE_BASED));
        long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long draft = jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan);
        long running = service.create(owner, WEEK, "running-generate").runId();
        var claim = worker.claim();
        var capture = worker.capture(claim);
        var candidate = PlanningEngine.generate(capture.inputs().snapshot());
        commands.apply(owner, plan, draft, "\"input-0\"", "apply-after-capture");
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var replay = executor.submit(() -> {
                ready.countDown();
                start.await();
                return service.create(owner, WEEK, "running-generate");
            });
            var replan = executor.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    service.create(owner, WEEK, "new-replan", REPLAN);
                    return "ACCEPTED";
                } catch (com.uit.se.doan2.edumate.common.error.AppException error) {
                    return error.getCode();
                }
            });
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(replay.get(20, TimeUnit.SECONDS).runId()).isEqualTo(running);
            assertThat(replan.get(20, TimeUnit.SECONDS)).isEqualTo("RUN_IN_PROGRESS");
        }
        worker.publish(claim, capture, new PlanningProvider.Result(candidate.allocations(), RULE_BASED));
        assertThat(service.get(owner, running).status()).isEqualTo(STALE);
        assertThat(service.get(owner, running).errorCode()).isEqualTo("REPLAN_REQUIRED");
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(draft);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select state from plan_revision where id=?", String.class, draft))
                .isEqualTo("ACTIVE");
    }

    @Test
    void replanNoChangeDoesNotCreateRevision() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long before = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        long run = service.create(owner, WEEK, "replan-noop", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var result = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        var view = service.get(owner, run);
        assertThat(view.status()).isEqualTo(SUCCEEDED);
        assertThat(view.replanOutcome()).isEqualTo("NO_CHANGE");
        assertThat(view.revisionId()).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(before);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN,
                Long.class, plan)).isNull();
    }

    @Test
    void replanHonorsOtherWeekReservationAndExcludesIneligibleTasks() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long task = jdbc.queryForObject("select id from academic_task where owner_id=?", Long.class, owner);
        long course = jdbc.queryForObject("select course_id from academic_task where id=?", Long.class, task);
        jdbc.update("update academic_task set remaining_minutes=240,estimated_minutes=240 where id=?", task);
        for (String kind : java.util.List.of("archived", "completed", "overdue")) {
            jdbc.update(INSERT_TASK + TASK_MINUTES_COLUMNS + " values(?,?,?,'OTHER',?,60,60,30)",
                    owner, course, kind, Timestamp.from(NOW.plusSeconds(86400 * 10)));
            long excluded = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
            if ("archived".equals(kind)) {
                jdbc.update("update academic_task set archived_at=? where id=?", Timestamp.from(NOW), excluded);
            } else if ("completed".equals(kind)) {
                jdbc.update("update academic_task set completed_at=?,remaining_minutes=0 where id=?",
                        Timestamp.from(NOW), excluded);
            } else {
                jdbc.update("update academic_task set deadline_at=? where id=?",
                        java.time.LocalDateTime.ofInstant(NOW.minusSeconds(3600), ZoneOffset.UTC), excluded);
            }
        }
        jdbc.update("insert into weekly_study_plan(owner_id,week_start,created_at,updated_at) values(?,?,?,?)",
                owner, WEEK.plusWeeks(1), Timestamp.from(NOW), Timestamp.from(NOW));
        long otherPlan = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update("insert into plan_revision(owner_id,plan_id,revision_no,state,source,input_version,"
                + "rules_version,zone_id,cutoff_at,created_at) values(?,?,1,'ACTIVE','MANUAL_ACTIVE',0,"
                + "'W5-1','UTC',?,?)", owner, otherPlan, Timestamp.from(NOW), Timestamp.from(NOW));
        long otherRevision = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update("update weekly_study_plan set active_revision_id=? where id=?", otherRevision, otherPlan);
        jdbc.update("insert into study_session(owner_id,plan_id,created_at) values(?,?,?)",
                owner, otherPlan, Timestamp.from(NOW));
        long logical = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        jdbc.update("insert into plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
                + "end_at,pinned,source,created_at) values(?,?,?,?,?,?,?,false,'MANUAL',?)", owner, otherPlan,
                otherRevision, logical, task, WEEK.plusWeeks(1).atTime(10, 0), WEEK.plusWeeks(1).atTime(11, 0),
                Timestamp.from(NOW));
        var otherAllocation = jdbc.queryForMap(
                "select * from plan_session where revision_id=? and logical_session_id=?",
                otherRevision, logical);
        long ledgerVersion = jdbc.queryForObject("select ledger_version from student_profile where user_id=?",
                Long.class, owner);
        long checkInCount = jdbc.queryForObject("select count(*) from session_check_in where owner_id=?",
                Long.class, owner);
        jdbc.update(BUMP_INPUT, owner);
        long run = service.create(owner, WEEK, "cross-week-replan", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        assertThat(captured.inputs().snapshot().tasks()).filteredOn(demand -> demand.id() == task)
                .singleElement().satisfies(demand -> assertThat(demand.reservedOtherWeeksMinutes()).isEqualTo(60));
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(candidate.valid()).isTrue();
        worker.publish(claim, captured, new PlanningProvider.Result(candidate.allocations(), RULE_BASED));
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForObject("select sum(timestampdiff(minute,start_at,end_at)) from plan_session "
                + "where revision_id=? and task_id=?", Integer.class, result.revisionId(), task)).isEqualTo(180);
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and task_id<>?",
                Integer.class, result.revisionId(), task)).isZero();
        assertThat(jdbc.queryForObject("select remaining_minutes from academic_task where id=?", Integer.class, task))
                .isEqualTo(240);
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, otherPlan)).isEqualTo(otherRevision);
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and logical_session_id=?",
                Integer.class, otherRevision, logical)).isEqualTo(1);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isEqualTo(result.revisionId());
        long version = jdbc.queryForObject(INPUT_VERSION_QUERY,
                Long.class, owner);
        commands.apply(owner, plan, result.revisionId(), INPUT_PREFIX + version + "\"", "apply-cross-week");
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(result.revisionId());
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, otherPlan)).isEqualTo(otherRevision);
        assertThat(jdbc.queryForMap("select * from plan_session where revision_id=? and logical_session_id=?",
                otherRevision, logical)).isEqualTo(otherAllocation);
        assertThat(jdbc.queryForObject("select remaining_minutes from academic_task where id=?", Integer.class, task))
                .isEqualTo(240);
        assertThat(jdbc.queryForObject("select ledger_version from student_profile where user_id=?", Long.class, owner))
                .isEqualTo(ledgerVersion);
        assertThat(jdbc.queryForObject("select count(*) from session_check_in where owner_id=?", Long.class, owner))
                .isEqualTo(checkInCount);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"EXACT", "SHIFT", "RETASK", "AMBIGUOUS"})
    void persistedReplanDiffKeepsOnlyExactFutureIdentity(String scenario) {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        var base = jdbc.queryForMap("select logical_session_id,task_id,start_at,end_at from plan_session "
                + "where revision_id=? order by start_at desc limit 1", active);
        long original = ((Number) base.get(LOGICAL_SESSION_ID)).longValue();
        long task = ((Number) base.get("task_id")).longValue();
        var start = jdbc.queryForObject("select start_at from plan_session where revision_id=? "
                + "order by start_at desc limit 1", java.time.LocalDateTime.class, active);
        var end = jdbc.queryForObject("select end_at from plan_session where revision_id=? "
                + "order by start_at desc limit 1", java.time.LocalDateTime.class, active);
        Long duplicateId = null;
        if ("AMBIGUOUS".equals(scenario)) {
            jdbc.update("insert into study_session(owner_id,plan_id,created_at) values(?,?,?)",
                    owner, plan, Timestamp.from(NOW));
            duplicateId = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
            jdbc.update("insert into plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,"
                    + "start_at,end_at,pinned,source,created_at) select owner_id,plan_id,revision_id,?,task_id,"
                    + "start_at,end_at,pinned,source,created_at from plan_session "
                    + "where revision_id=? and logical_session_id=?", duplicateId, active, original);
        }
        long replacementTask = task;
        if ("RETASK".equals(scenario)) {
            long course = jdbc.queryForObject("select course_id from academic_task where id=?", Long.class, task);
            jdbc.update(INSERT_TASK + TASK_MINUTES_COLUMNS
                    + " values(?,?,?,'OTHER',?,60,60,30)", owner, course, "Replacement task",
                    Timestamp.from(NOW.plusSeconds(86400 * 10)));
            replacementTask = jdbc.queryForObject(LAST_INSERT_ID, Long.class);
        } else {
            jdbc.update("update academic_task set remaining_minutes=180,estimated_minutes=180 where owner_id=?",
                    owner);
        }
        jdbc.update(BUMP_INPUT, owner);
        long run = service.create(owner, WEEK, "identity-diff", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var allocations = new java.util.ArrayList<>(captured.inputs().snapshot().protectedAllocations());
        var offset = "SHIFT".equals(scenario) ? 15 : 0;
        allocations.add(new com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation(original,
                replacementTask,
                start.plusMinutes(offset), end.plusMinutes(offset), false, false));
        allocations.add(new com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation(9002, task,
                start.plusDays(1), end.plusDays(1), false, false));
        assertThat(PlanningEngine.validate(captured.inputs().snapshot(), allocations).valid()).isTrue();
        var duplicate = new java.util.ArrayList<>(allocations);
        duplicate.add(allocations.getLast());
        assertThat(PlanningEngine.validate(captured.inputs().snapshot(), duplicate).valid()).isFalse();
        worker.publish(claim, captured, new PlanningProvider.Result(allocations, RULE_BASED));
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        var revision = (com.uit.se.doan2.edumate.planning.service.PlanningQueryService.Revision)
                queries.revision(owner, plan, result.revisionId()).body();
        if ("SHIFT".equals(scenario) || "RETASK".equals(scenario)) {
            assertThat(revision.diff().removed()).contains(original);
            assertThat(revision.diff().added()).hasSize(2).doesNotContain(original);
        } else {
            assertThat(revision.diff().unchanged()).contains(original);
            assertThat(revision.diff().removed()).doesNotContain(original);
            assertThat(revision.diff().added()).hasSize(1);
            if (duplicateId != null) {
                assertThat(revision.diff().removed()).contains(duplicateId);
            }
        }
        assertThat(revision.diff().moved()).isEmpty();
    }

    @Test
    void replanPublishRejectsInputRace() {
        long owner = owner();
        setupActiveForReplan(owner);
        long run = service.create(owner, WEEK, "replan-race", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var result = PlanningEngine.generate(captured.inputs().snapshot());
        jdbc.update(BUMP_INPUT, owner);
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        assertThat(service.get(owner, run).status()).isEqualTo(STALE);
        assertThat(service.get(owner, run).revisionId()).isNull();
    }

    @Test
    void replanRejectsDestructiveZeroCandidate() {
        long owner = owner();
        setupActiveForReplan(owner);
        long before = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        long run = service.create(owner, WEEK, "replan-empty", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        worker.publish(claim, captured,
                new PlanningProvider.Result(captured.inputs().snapshot().protectedAllocations(), RULE_BASED));
        var view = service.get(owner, run);
        assertThat(view.status()).isEqualTo("FAILED");
        assertThat(view.replanOutcome()).isEqualTo("DESTRUCTIVE_ZERO_ALLOCATION");
        assertThat(view.revisionId()).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(before);
    }

    @Test
    void replanPartialCapacityPublishesReviewableDraft() {
        long owner = owner();
        setupActiveForReplan(owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        long run = service.create(owner, WEEK, "replan-partial", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var result = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(result.valid()).isTrue();
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        var view = service.get(owner, run);
        assertThat(view.status()).isEqualTo(SUCCEEDED);
        assertThat(view.replanOutcome()).isEqualTo("PARTIAL_CAPACITY");
        assertThat(view.revisionId()).isNotNull();
        assertThat(view.replanWarnings()).anySatisfy(warning -> {
            assertThat(warning.code()).isEqualTo("UNSCHEDULED_DEMAND");
            assertThat(warning.unscheduledMinutes()).isPositive();
        });
    }

    @Test
    void replanWeekRolloverBeforeCommitRollsBackDraftAndEndsStale() {
        long owner = owner();
        setupActiveForReplan(owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        long before = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        long run = service.create(owner, WEEK, "replan-rollover", REPLAN).runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var result = PlanningEngine.generate(captured.inputs().snapshot());
        Instant nextWeek = WEEK.plusWeeks(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(
                Clock.fixed(NOW, ZoneOffset.UTC), Clock.fixed(nextWeek, ZoneOffset.UTC));
        worker.publish(claim, captured, new PlanningProvider.Result(result.allocations(), RULE_BASED));
        var view = service.get(owner, run);
        assertThat(view.status()).isEqualTo(STALE);
        assertThat(view.errorCode()).isEqualTo("REPLAN_WINDOW_CLOSED");
        assertThat(view.revisionId()).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(before);
    }

    @Test
    void replanDeterministicRunsThroughProductionPoll() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        var runs = new PlanningRunService(repository, profiles, clock, provider, PlanningStrategyType.DETERMINISTIC);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-production-poll", REPLAN).runId());
        var poller = new PlanningWorker(worker, provider, clock,
                java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.replanOutcome()).isEqualTo("PARTIAL_CAPACITY");
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForObject("select source from plan_revision where id=?", String.class,
                result.revisionId())).isEqualTo(REPLAN);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class,
                plan)).isEqualTo(result.revisionId());
    }

    @Test
    void replanWorkflowPollPreservesProtectedSource() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN,
                Long.class, plan);
        var protectedRow = jdbc.queryForMap("select logical_session_id,source from plan_session where revision_id=? "
                + "order by start_at limit 1", base);
        long course = jdbc.queryForObject("select id from course where owner_id=?", Long.class, owner);
        jdbc.update(INSERT_TASK
                        + "estimated_minutes,remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                owner, course, "New simulated task", Timestamp.from(NOW.plusSeconds(86400)));
        jdbc.update(BUMP_INPUT, owner);
        var scripted = new PlanningProvider((role, input, deadline) ->
                "{\"allocations\":[{\"task\":\"t2\",\"start\":3660,\"end\":3720},"
                        + "{\"task\":\"t1\",\"start\":3735,\"end\":3795}]}");
        var acceptClock = mock(Clock.class);
        when(acceptClock.instant()).thenAnswer(call -> Instant.now());
        when(acceptClock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        var runs = new PlanningRunService(repository, profiles, acceptClock, scripted, PlanningStrategyType.WORKFLOW);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-workflow-poll", REPLAN).runId());
        var poller = new PlanningWorker(worker, scripted, clock,
                java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy(scripted),
                        new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        var result = service.get(owner, run);
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.actualStrategy')) "
                + FROM_RUN, String.class, run)).isEqualTo("WORKFLOW");
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.replanOutcome()).isEqualTo(CHANGED);
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForMap("select logical_session_id,source from plan_session "
                + "where revision_id=? and logical_session_id=?", result.revisionId(),
                protectedRow.get(LOGICAL_SESSION_ID))).isEqualTo(protectedRow);
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and source='AI'",
                Long.class, result.revisionId())).isPositive();
    }

    @Test
    void replanWorkflowFailureFallsBackThroughProductionPublish() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN,
                Long.class, plan);
        var protectedRow = jdbc.queryForMap("select logical_session_id,source from plan_session where revision_id=? "
                + "order by start_at limit 1", base);
        long course = jdbc.queryForObject("select id from course where owner_id=?", Long.class, owner);
        jdbc.update(INSERT_TASK
                        + "estimated_minutes,remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                owner, course, "New simulated task", Timestamp.from(NOW.plusSeconds(86400)));
        jdbc.update(BUMP_INPUT, owner);
        var scripted = new PlanningProvider((role, input, deadline) -> "not-json");
        var acceptClock = mock(Clock.class);
        when(acceptClock.instant()).thenAnswer(call -> Instant.now());
        when(acceptClock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        var runs = new PlanningRunService(repository, profiles, acceptClock, scripted, PlanningStrategyType.WORKFLOW);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-workflow-fallback", REPLAN).runId());
        var poller = new PlanningWorker(worker, scripted, clock,
                java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy(scripted),
                        new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        var result = service.get(owner, run);
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.actualStrategy')) "
                + FROM_RUN, String.class, run)).isEqualTo("DETERMINISTIC");
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.replanOutcome()).isEqualTo(CHANGED);
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForMap("select logical_session_id,source from plan_session "
                + "where revision_id=? and logical_session_id=?", result.revisionId(),
                protectedRow.get(LOGICAL_SESSION_ID))).isEqualTo(protectedRow);
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.outcome')) "
                + FROM_RUN, String.class, run)).isEqualTo("FALLBACK");
    }

    @Test
    void emptyWorkflowCandidateUsesVerifiedFallbackForReplan() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        long protectedId = jdbc.queryForObject("select id from plan_session where revision_id=? "
                + "order by start_at limit 1", Long.class, active);
        jdbc.update("delete from plan_session where revision_id=? and id<>?", active, protectedId);
        jdbc.update(BUMP_INPUT, owner);
        var empty = new PlanningProvider((role, input, deadline) -> "{\"allocations\":[]}");
        var acceptClock = mock(Clock.class);
        when(acceptClock.instant()).thenAnswer(call -> Instant.now());
        when(acceptClock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        var runs = new PlanningRunService(repository, profiles, acceptClock, empty, PlanningStrategyType.WORKFLOW);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "empty-workflow", REPLAN).runId());
        var poller = new PlanningWorker(worker, empty, clock,
                java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy(empty),
                        new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.replanOutcome()).isEqualTo(CHANGED);
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.outcome')) "
                + FROM_RUN, String.class, run)).isEqualTo("FALLBACK");
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and source='AI'",
                Long.class, result.revisionId())).isZero();
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = PlanningStrategyType.class,
            names = {"WORKFLOW", "SINGLE_AGENT", "MULTI_AGENT"})
    void replanInterruptedDuringTransportClosesSocketWithoutPublishing(PlanningStrategyType type) throws Exception {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        try (var peer = new com.uit.se.doan2.edumate.planning.provider.StalledReplanTransportFixture()) {
            var http = peer.provider();
            var acceptClock = mock(Clock.class);
            when(acceptClock.instant()).thenAnswer(call -> Instant.now());
            when(acceptClock.withZone(org.mockito.ArgumentMatchers.any()))
                    .thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
            var runs = new PlanningRunService(repository, profiles, acceptClock, http, type);
            runs.setPlans(plans);
            long run = tx.execute(status -> runs.create(owner, WEEK, "replan-http-cancel", REPLAN).runId());
            var multi = new com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy(
                    http, mock(TraceRecorder.class));
            var poller = new PlanningWorker(worker, http, clock,
                    java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy(
                                    http, mock(TraceRecorder.class)),
                            new com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy(http), multi,
                            new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                    mock(TraceRecorder.class));
            var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
            var thread = new Thread(() -> {
                try {
                    poller.poll();
                } catch (Throwable thrown) {
                    failure.set(thrown);
                }
            });
            try {
                thread.start();
                assertThat(peer.received()).isTrue();
                thread.interrupt();
                thread.join(10000);
                assertThat(thread.isAlive()).isFalse();
                assertThat(failure.get()).isNull();
                assertThat(peer.disconnected()).isTrue();
            } finally {
                thread.interrupt();
                poller.shutdown();
                multi.shutdown();
            }
            assertThat(service.get(owner, run).status()).isEqualTo(FAILED);
            assertThat(service.get(owner, run).errorCode()).isEqualTo("COMPUTE_INTERRUPTED");
            assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(revisionsBefore);
            assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
            assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
        }
    }

    @Test
    void replanDeadlineCancelsInflightWorkflowTransportWithoutPublishing() throws Exception {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        try (var peer = new com.uit.se.doan2.edumate.planning.provider.StalledReplanTransportFixture()) {
            var http = peer.provider();
            var accepted = Instant.now().minusSeconds(51);
            var acceptClock = mock(Clock.class);
            when(acceptClock.instant()).thenReturn(accepted);
            when(acceptClock.withZone(org.mockito.ArgumentMatchers.any()))
                    .thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
            var runs = new PlanningRunService(repository, profiles, acceptClock, http, PlanningStrategyType.WORKFLOW);
            runs.setPlans(plans);
            long run = tx.execute(status -> runs.create(owner, WEEK, "replan-http-deadline", REPLAN).runId());
            var advanced = new java.util.concurrent.atomic.AtomicBoolean();
            var pollClock = mock(Clock.class);
            when(pollClock.instant()).thenAnswer(call -> advanced.get() ? accepted.plusSeconds(61) : Instant.now());
            var poller = new PlanningWorker(worker, http, pollClock,
                    java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.WorkflowPlanningStrategy(http),
                            new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                    mock(TraceRecorder.class));
            var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
            var thread = new Thread(() -> {
                try {
                    poller.poll();
                } catch (Throwable thrown) {
                    failure.set(thrown);
                }
            });
            try {
                thread.start();
                assertThat(peer.received()).isTrue();
                advanced.set(true);
                thread.join(10000);
                assertThat(thread.isAlive()).isFalse();
                assertThat(failure.get()).isNull();
                assertThat(peer.disconnected()).isTrue();
            } finally {
                thread.interrupt();
                poller.shutdown();
            }
            assertThat(service.get(owner, run).status()).isEqualTo(FAILED);
            assertThat(service.get(owner, run).errorCode()).isEqualTo(DEADLINE_EXCEEDED);
            assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(revisionsBefore);
            assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
            assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
        }
    }

    @Test
    void generatedEmptyDraftCannotBeApplied() {
        long owner = owner();
        long run = service.create(owner, WEEK, "empty-generate").runId();
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        assertThat(candidate.allocations()).isEmpty();
        worker.publish(claim, captured, new PlanningProvider.Result(candidate.allocations(), RULE_BASED));
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        long plan = jdbc.queryForObject("select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long draft = result.revisionId();
        assertThatThrownBy(() -> commands.apply(owner, plan, draft, "\"input-0\"", "apply-empty"))
                .hasMessageContaining("EMPTY_DRAFT");
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isNull();
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isEqualTo(draft);
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(1);
    }

    @Test
    void replanFuturePinConflictingWithNewBusyDoesNotPublish() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        var pin = jdbc.queryForMap("select id,logical_session_id,task_id,start_at,end_at from plan_session "
                + "where revision_id=? order by start_at desc limit 1", active);
        jdbc.update("update plan_session set pinned=true,source='MANUAL',override_origin_allocation_id=id "
                + "where id=?", pin.get("id"));
        var start = jdbc.queryForObject("select start_at from plan_session where id=?",
                java.time.LocalDateTime.class, pin.get("id"));
        var end = jdbc.queryForObject("select end_at from plan_session where id=?",
                java.time.LocalDateTime.class, pin.get("id"));
        long inputVersion = jdbc.queryForObject(INPUT_VERSION_QUERY,
                Long.class, owner);
        availability.mutate(owner, "POST", null, INPUT_PREFIX + inputVersion + "\"", "old-busy", java.util.Map.of(
                "title", "Simulated old busy", "kind", "ONE_OFF", "localDate", start.toLocalDate().toString(),
                "startMinute", start.getHour() * 60 + start.getMinute(),
                "endMinute", end.getHour() * 60 + end.getMinute()));
        long oldBusy = jdbc.queryForObject("select max(id) from busy_block where owner_id=?", Long.class, owner);
        jdbc.update("insert into manual_override_audit(owner_id,actor_id,allocation_id,action,details_json,"
                + "created_at) values(?,?,?,'SESSION_BUSY_OVERRIDE',JSON_OBJECT('conflicts',JSON_ARRAY("
                + "JSON_OBJECT('blockId',?,'startAt',?,'endAt',?))),?)", owner, owner, pin.get("id"), oldBusy,
                start.toInstant(ZoneOffset.UTC).toString(), end.toInstant(ZoneOffset.UTC).toString(),
                Timestamp.from(NOW));
        long baseline = service.create(owner, WEEK, "audit-baseline", REPLAN).runId();
        var baselineClaim = worker.claim();
        assertThat(baselineClaim.id()).isEqualTo(baseline);
        var snapshot = worker.capture(baselineClaim).inputs().snapshot();
        long logical = ((Number) pin.get(LOGICAL_SESSION_ID)).longValue();
        assertThat(snapshot.preservedOverrideOrigins()).containsEntry(logical, ((Number) pin.get("id")).longValue());
        assertThat(PlanningEngine.validate(snapshot, snapshot.protectedAllocations()).violations())
                .noneMatch(v -> v.code().equals("UNAVAILABLE"));
        worker.fail(baselineClaim, "TEST_FINISHED", null, null);
        var metadata = jdbc.queryForMap("select source,reason_facts,override_origin_allocation_id from plan_session "
                + "where id=?", pin.get("id"));
        inputVersion = jdbc.queryForObject(INPUT_VERSION_QUERY,
                Long.class, owner);
        availability.mutate(owner, "PATCH", oldBusy, INPUT_PREFIX + inputVersion + "\"", "new-busy", java.util.Map.of(
                "title", "Simulated busy", "kind", "ONE_OFF", "localDate", start.toLocalDate().toString(),
                "startMinute", start.getHour() * 60 + start.getMinute() + 1,
                "endMinute", end.getHour() * 60 + end.getMinute()));
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        var runs = new PlanningRunService(repository, profiles, clock, provider, PlanningStrategyType.DETERMINISTIC);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "pin-conflict", REPLAN).runId());
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        var poller = new PlanningWorker(worker, provider, clock, java.util.List.of(strategy),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(FAILED);
        assertThat(result.replanOutcome()).isEqualTo("PINNED_CONFLICT");
        assertThat(result.revisionId()).isNull();
        assertThat(result.replanWarnings()).anySatisfy(w -> {
            assertThat(w.code()).isEqualTo("UNAVAILABLE");
            assertThat(w.logicalSessionId()).isEqualTo(((Number) pin.get(LOGICAL_SESSION_ID)).longValue());
            assertThat(w.taskId()).isEqualTo(((Number) pin.get("task_id")).longValue());
            assertThat(w.startAt()).isEqualTo(start.toInstant(ZoneOffset.UTC));
            assertThat(w.endAt()).isEqualTo(end.toInstant(ZoneOffset.UTC));
        });
        assertThat(jdbc.queryForMap("select source,reason_facts,override_origin_allocation_id from plan_session "
                + "where id=?", pin.get("id"))).isEqualTo(metadata);
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(revisionsBefore);
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
    }

    @Test
    void newBusyConflictingWithPublishedPinMakesApplyStale() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        long pin = jdbc.queryForObject("select id from plan_session where revision_id=? "
                + "order by start_at desc limit 1", Long.class, active);
        jdbc.update("update plan_session set pinned=true where id=?", pin);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        long run = service.create(owner, WEEK, "apply-pin-race", REPLAN).runId();
        var claim = worker.claim();
        var capture = worker.capture(claim);
        var candidate = PlanningEngine.generate(capture.inputs().snapshot());
        assertThat(candidate.valid()).isTrue();
        worker.publish(claim, capture, new PlanningProvider.Result(candidate.allocations(), RULE_BASED));
        long draft = service.get(owner, run).revisionId();
        long version = jdbc.queryForObject(INPUT_VERSION_QUERY, Long.class, owner);
        var start = jdbc.queryForObject("select start_at from plan_session where id=?",
                java.time.LocalDateTime.class, pin);
        var end = jdbc.queryForObject("select end_at from plan_session where id=?",
                java.time.LocalDateTime.class, pin);
        var busy = availability.mutate(owner, "POST", null, INPUT_PREFIX + version + "\"", "pin-new-busy",
                java.util.Map.of("title", "Simulated busy", "kind", "ONE_OFF",
                        "localDate", start.toLocalDate().toString(),
                        "startMinute", start.getHour() * 60 + start.getMinute(),
                        "endMinute", end.getHour() * 60 + end.getMinute()));
        var live = snapshots.assemble(owner, WEEK).snapshot();
        assertThat(PlanningEngine.validate(live, live.protectedAllocations()).violations())
                .anySatisfy(finding -> assertThat(finding.code()).isEqualTo("UNAVAILABLE"));
        for (long match : new long[] {version, busy.version()}) {
            assertThatThrownBy(() -> commands.apply(owner, plan, draft, INPUT_PREFIX + match + "\"", "pin-apply"))
                    .isInstanceOfSatisfying(com.uit.se.doan2.edumate.common.error.AppException.class,
                            error -> assertThat(error.getCode()).isEqualTo("STALE_PLAN"));
        }
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isEqualTo(draft);
        assertThat(jdbc.queryForObject("select count(*) from command_receipt where owner_id=? and idempotency_key=?",
                Integer.class, owner, "pin-apply")).isZero();
        assertThat(jdbc.queryForObject("select count(*) from weekly_replan_signal_ack where owner_id=?",
                Integer.class, owner)).isZero();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = PlanningStrategyType.class,
            names = {"SINGLE_AGENT", "MULTI_AGENT"})
    void replanNativeToolStrategyRunsThroughProductionPoll(PlanningStrategyType type) throws Exception {
        assertNativeReplan(type, false);
    }

    @Test
    void replanVerifiedNativeCandidateSurvivesProviderFailureAsPartial() throws Exception {
        assertNativeReplan(PlanningStrategyType.SINGLE_AGENT, true);
    }

    private void assertNativeReplan(PlanningStrategyType type, boolean failAfterValidation) throws Exception {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN,
                Long.class, plan);
        var protectedRow = jdbc.queryForMap("select logical_session_id,source from plan_session where revision_id=? "
                + "order by start_at limit 1", base);
        long course = jdbc.queryForObject("select id from course where owner_id=?", Long.class, owner);
        jdbc.update(INSERT_TASK
                        + "estimated_minutes,remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                owner, course, "New simulated task", Timestamp.from(NOW.plusSeconds(86400)));
        jdbc.update(BUMP_INPUT, owner);
        try (var fixture = new com.uit.se.doan2.edumate.planning.provider.NativeReplanFixture(
                type == PlanningStrategyType.MULTI_AGENT, failAfterValidation)) {
            var scripted = fixture.provider();
            var acceptClock = mock(Clock.class);
            when(acceptClock.instant()).thenAnswer(call -> Instant.now());
            when(acceptClock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
            var runs = new PlanningRunService(repository, profiles, acceptClock, scripted, type);
            runs.setPlans(plans);
            long run = tx.execute(status -> runs.create(owner, WEEK, "replan-native-poll", REPLAN).runId());
            var multi = new com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy(
                    scripted, mock(TraceRecorder.class));
            var poller = new PlanningWorker(worker, scripted, clock,
                    java.util.List.of(new com.uit.se.doan2.edumate.planning.provider.SingleAgentPlanningStrategy(
                                    scripted, mock(TraceRecorder.class)), multi,
                            new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                    mock(TraceRecorder.class));
            try {
                poller.poll();
            } finally {
                poller.shutdown();
                multi.shutdown();
            }
            var result = service.get(owner, run);
            assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.actualStrategy')) "
                    + FROM_RUN, String.class, run)).isEqualTo(type.name());
            if (failAfterValidation) {
                assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.outcome')) "
                        + FROM_RUN, String.class, run)).isEqualTo("PARTIAL");
            }
            assertThat(result.status()).isEqualTo(SUCCEEDED);
            assertThat(result.replanOutcome()).isEqualTo(CHANGED);
            assertThat(result.revisionId()).isNotNull();
            assertThat(jdbc.queryForMap("select logical_session_id,source from plan_session "
                    + "where revision_id=? and logical_session_id=?", result.revisionId(),
                    protectedRow.get(LOGICAL_SESSION_ID))).isEqualTo(protectedRow);
            assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and source='AI'",
                    Long.class, result.revisionId())).isPositive();
        }
    }

    @Test
    void replanQueueConsumesComputeBudgetAndFallsBackBeforeHardDeadline() {
        long owner = owner();
        setupActiveForReplan(owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        var runs = new PlanningRunService(repository, profiles, clock, provider, PlanningStrategyType.WORKFLOW);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-queue-budget", REPLAN).runId());
        var requested = mock(PlanningStrategy.class);
        when(requested.type()).thenReturn(PlanningStrategyType.WORKFLOW);
        when(requested.fallbackOnFailure()).thenReturn(true);
        when(clock.instant()).thenReturn(NOW.plusSeconds(55));
        var poller = new PlanningWorker(worker, provider, clock,
                java.util.List.of(requested,
                        new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy()),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        org.mockito.Mockito.verify(requested, org.mockito.Mockito.never()).execute(any(), any());
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.revisionId()).isNotNull();
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.outcome')) "
                + FROM_RUN, String.class, run)).isEqualTo("FALLBACK");
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.actualStrategy')) "
                + FROM_RUN, String.class, run)).isEqualTo("DETERMINISTIC");
    }

    @Test
    void replanCandidateFinishingAfterHardDeadlineCannotPublish() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        Long activeBefore = jdbc.queryForObject(ACTIVE_BY_PLAN,
                Long.class, plan);
        var runs = new PlanningRunService(repository, profiles, clock, provider, PlanningStrategyType.WORKFLOW);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-hard-deadline", REPLAN).runId());
        var requested = mock(PlanningStrategy.class);
        when(requested.type()).thenReturn(PlanningStrategyType.WORKFLOW);
        when(requested.execute(any(), any())).thenAnswer(invocation -> {
            var candidate = PlanningEngine.generate(invocation.getArgument(0));
            when(clock.instant()).thenReturn(NOW.plusSeconds(61));
            return candidate;
        });
        var poller = new PlanningWorker(worker, provider, clock, java.util.List.of(requested),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(FAILED);
        assertThat(result.errorCode()).isEqualTo(DEADLINE_EXCEEDED);
        assertThat(result.revisionId()).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(revisionsBefore);
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN,
                Long.class, plan)).isEqualTo(activeBefore);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN,
                Long.class, plan)).isNull();
    }

    @Test
    void replanCandidateBecomesStartedDuringComputeCannotPublish() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        jdbc.update("update plan_session set start_at=date_add(start_at, interval 1 minute),"
                + "end_at=date_add(end_at, interval 1 minute) where revision_id=?", active);
        assertThat(jdbc.queryForObject("select min(start_at) from plan_session where revision_id=?",
                java.time.LocalDateTime.class, active))
                .isEqualTo(java.time.LocalDateTime.ofInstant(NOW.plusSeconds(60), ZoneOffset.UTC));
        jdbc.update(EXPAND_DEMAND, owner);
        jdbc.update(BUMP_INPUT, owner);
        long version = jdbc.queryForObject(INPUT_VERSION_QUERY,
                Long.class, owner);
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        when(clock.instant()).thenReturn(NOW.plusSeconds(30));
        var runs = new PlanningRunService(repository, profiles, clock, provider, PlanningStrategyType.WORKFLOW);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-start-race", REPLAN).runId());
        var requested = mock(PlanningStrategy.class);
        when(requested.type()).thenReturn(PlanningStrategyType.WORKFLOW);
        when(requested.usesModel()).thenReturn(true);
        when(requested.provenance()).thenReturn("AI");
        when(requested.execute(any(), any())).thenAnswer(invocation -> {
            var candidate = PlanningEngine.generate(invocation.getArgument(0));
            assertThat(candidate.valid()).isTrue();
            assertThat(candidate.allocations()).anyMatch(row ->
                    row.start().toInstant(ZoneOffset.UTC).equals(NOW.plusSeconds(60)));
            when(clock.instant()).thenReturn(NOW.plusSeconds(61));
            return candidate;
        });
        var poller = new PlanningWorker(worker, provider, clock, java.util.List.of(requested),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(STALE);
        assertThat(result.revisionId()).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(revisionsBefore);
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
        assertThat(jdbc.queryForObject(INPUT_VERSION_QUERY,
                Long.class, owner)).isEqualTo(version);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"80,false,NO_ELIGIBLE_DEMAND,RESIDUAL_BELOW_MINIMUM,20",
            "120,true,NO_CAPACITY,NO_AVAILABLE_SLOTS,60"})
    void replanPreflightTerminalKeepsActiveAndReportsResidual(int remaining, boolean shortDeadline,
            String outcome, String warningCode, int warningMinutes) {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long active = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        long protectedId = jdbc.queryForObject(
                "select id from plan_session where revision_id=? order by start_at limit 1", Long.class, active);
        jdbc.update("delete from plan_session where revision_id=? and id<>?", active, protectedId);
        jdbc.update("update academic_task set remaining_minutes=? where owner_id=?", remaining, owner);
        if (shortDeadline) {
            jdbc.update("update academic_task set deadline_at=(select date_add(start_at, interval 31 minute) "
                    + "from plan_session where id=?) where owner_id=?", protectedId, owner);
        }
        jdbc.update(BUMP_INPUT, owner);
        long revisionsBefore = jdbc.queryForObject(REVISION_COUNT, Long.class, owner);
        var runs = new PlanningRunService(repository, profiles, clock, provider, PlanningStrategyType.DETERMINISTIC);
        runs.setPlans(plans);
        long run = tx.execute(status -> runs.create(owner, WEEK, "replan-preflight", REPLAN).runId());
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        var poller = new PlanningWorker(worker, provider, clock, java.util.List.of(strategy),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.replanOutcome()).isEqualTo(outcome);
        assertThat(result.revisionId()).isNull();
        assertThat(result.replanWarnings()).anySatisfy(w -> {
            assertThat(w.code()).isEqualTo(warningCode);
            assertThat(w.unscheduledMinutes()).isEqualTo(warningMinutes);
        });
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(revisionsBefore);
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(active);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
    }

    @Test
    void unrelatedTaskIdMatchingPinnedSessionIdDoesNotBlockProductionReplan() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        long course = jdbc.queryForObject("select id from course where owner_id=?", Long.class, owner);
        long sharedId = jdbc.queryForObject("select greatest((select max(id) from academic_task),"
                + "(select max(id) from study_session))+1", Long.class);
        jdbc.update("insert into study_session(id,owner_id,plan_id,created_at) values(?,?,?,?)",
                sharedId, owner, plan, Timestamp.from(NOW));
        jdbc.update("update plan_session set logical_session_id=?,pinned=true where revision_id=? and start_at>?",
                sharedId, base, Timestamp.from(NOW));
        jdbc.update("insert into academic_task(id,owner_id,course_id,title,type,deadline_at," + TASK_MINUTES_COLUMNS
                + " values(?,?,?,?,'OTHER',?,60,60,30)",
                sharedId, owner, course, "Priority collision task", Timestamp.from(NOW.plusSeconds(86400)));
        jdbc.update(BUMP_INPUT, owner);
        var snapshot = snapshots.assemble(owner, WEEK).snapshot();
        assertThat(PlanningEngine.validate(snapshot, snapshot.protectedAllocations()).violations())
                .anySatisfy(finding -> {
                    assertThat(finding.code()).isEqualTo("PRIORITY_BELOW_FALLBACK");
                    assertThat(finding.evidence()).isEqualTo(Long.toString(sharedId));
                });
        long run = createPreflightRun(owner, PlanningStrategyType.DETERMINISTIC);
        pollPreflight(new com.uit.se.doan2.edumate.planning.provider.DeterministicPlanningStrategy());
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(SUCCEEDED);
        assertThat(result.revisionId()).isNotNull();
        assertThat(result.replanOutcome()).isEqualTo(CHANGED);
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and task_id=?",
                Long.class, result.revisionId(), sharedId)).isPositive();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "false,SUCCEEDED,NO_CAPACITY", "true,FAILED,DESTRUCTIVE_ZERO_ALLOCATION"})
    void strictShortBreakPreflightEndsWithoutStartingWorkflow(boolean keepEditable, String status, String outcome) {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        var end = jdbc.queryForObject("select min(end_at) from plan_session where revision_id=?",
                Timestamp.class, base);
        jdbc.update("update academic_task set deadline_at=? where owner_id=?",
                Timestamp.from(end.toInstant().plusSeconds(44 * 60)), owner);
        if (!keepEditable) {
            jdbc.update("delete from plan_session where revision_id=? and start_at>?", base, Timestamp.from(NOW));
        }
        jdbc.update(BUMP_INPUT, owner);
        long run = createPreflightRun(owner, PlanningStrategyType.WORKFLOW);
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.WORKFLOW);
        pollPreflight(strategy);
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        assertPreflightDidNotPublish(owner, plan, base, run, status, outcome);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void preflightGuardDiscardsNoDemandOutcomeCrossingTerminalCommit(boolean expires) {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        jdbc.update("update academic_task set remaining_minutes=60 where owner_id=?", owner);
        jdbc.update("delete from plan_session where revision_id=? and start_at>?", base, Timestamp.from(NOW));
        jdbc.update(BUMP_INPUT, owner);
        long run = createPreflightRun(owner, PlanningStrategyType.DETERMINISTIC);
        var current = Clock.fixed(NOW, ZoneOffset.UTC);
        when(clock.withZone(any())).thenReturn(current, current).thenAnswer(call -> {
            if (expires) {
                when(clock.instant()).thenReturn(NOW.plusSeconds(60));
                return current;
            }
            return Clock.fixed(WEEK.plusWeeks(1).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        });
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        pollPreflight(strategy);
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        String status = expires ? FAILED : STALE;
        String error = expires ? DEADLINE_EXCEEDED : "REPLAN_WINDOW_CLOSED";
        assertPreflightDidNotPublish(owner, plan, base, run, status, null);
        var result = service.get(owner, run);
        assertThat(result.errorCode()).isEqualTo(error);
        assertThat(result.replanWarnings()).isEmpty();
        assertThat(jdbc.queryForObject("select json_unquote(json_extract(terminal_json,'$.termination')) "
                + FROM_RUN, String.class, run)).isEqualTo(error);
    }

    @Test
    void replanPreflightStalesWhenEditableSessionBeginsBeforeCommit() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        var futureStart = jdbc.queryForObject("select max(start_at) from plan_session where revision_id=?",
                Timestamp.class, base).toInstant();
        jdbc.update("update academic_task set remaining_minutes=20 where owner_id=?", owner);
        jdbc.update(BUMP_INPUT, owner);
        var accepted = futureStart.minusSeconds(30);
        when(clock.instant()).thenReturn(accepted);
        long run = createPreflightRun(owner, PlanningStrategyType.DETERMINISTIC);
        var localClock = Clock.fixed(accepted, ZoneOffset.UTC);
        when(clock.withZone(any())).thenReturn(localClock, localClock).thenAnswer(call -> {
            when(clock.instant()).thenReturn(futureStart);
            return localClock;
        });
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        pollPreflight(strategy);
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        assertPreflightDidNotPublish(owner, plan, base, run, STALE, null);
        assertThat(service.get(owner, run).errorCode()).isEqualTo("STALE_PLAN");
        assertThat(service.get(owner, run).replanWarnings()).isEmpty();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void preflightStopsIncompleteSearchWithoutClaimingNoCapacity(boolean interrupted) {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        var end = jdbc.queryForObject("select min(end_at) from plan_session where revision_id=?",
                Timestamp.class, base);
        jdbc.update("update academic_task set deadline_at=? where owner_id=?",
                Timestamp.from(end.toInstant().plusSeconds(44 * 60)), owner);
        jdbc.update(BUMP_INPUT, owner);
        long run = createPreflightRun(owner, PlanningStrategyType.DETERMINISTIC);
        when(clock.instant()).thenReturn(NOW.plusSeconds(54));
        var computeClock = mock(Clock.class);
        var samples = new java.util.concurrent.atomic.AtomicInteger();
        when(computeClock.instant()).thenAnswer(call -> {
            int sample = samples.incrementAndGet();
            if (sample == 10 && interrupted) {
                Thread.currentThread().interrupt();
            }
            return NOW.plusSeconds(!interrupted && sample >= 10 ? 55 : 54);
        });
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        var poller = new PlanningWorker(worker, provider, computeClock, java.util.List.of(strategy),
                mock(TraceRecorder.class));
        try {
            poller.poll();
            assertThat(Thread.currentThread().isInterrupted()).isEqualTo(interrupted);
        } finally {
            Thread.interrupted();
            poller.shutdown();
        }
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        assertThat(samples.get()).isGreaterThanOrEqualTo(10);
        assertPreflightDidNotPublish(owner, plan, base, run, FAILED, null);
        assertThat(service.get(owner, run).errorCode())
                .isEqualTo(interrupted ? "COMPUTE_INTERRUPTED" : "COMPUTE_DEADLINE_EXCEEDED");
    }

    @Test
    void preflightDoesNotOverwriteReplacementClaimBeforeTerminalWrite() {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long base = jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan);
        jdbc.update("update academic_task set remaining_minutes=60 where owner_id=?", owner);
        jdbc.update("delete from plan_session where revision_id=? and start_at>?", base, Timestamp.from(NOW));
        jdbc.update(BUMP_INPUT, owner);
        long run = createPreflightRun(owner, PlanningStrategyType.DETERMINISTIC);
        var replacement = UUID.randomUUID().toString();
        var computeClock = mock(Clock.class);
        var samples = new java.util.concurrent.atomic.AtomicInteger();
        when(computeClock.instant()).thenAnswer(call -> {
            if (samples.incrementAndGet() == 6) {
                jdbc.update("update planning_run set claim_token=? where id=? and status='RUNNING'", replacement, run);
            }
            return NOW;
        });
        var strategy = mock(PlanningStrategy.class);
        when(strategy.type()).thenReturn(PlanningStrategyType.DETERMINISTIC);
        var poller = new PlanningWorker(worker, provider, computeClock, java.util.List.of(strategy),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
        org.mockito.Mockito.verify(strategy, org.mockito.Mockito.never()).execute(any(), any());
        assertPreflightDidNotPublish(owner, plan, base, run, "RUNNING", null);
        var live = repository.findByOwnerIdAndId(owner, run).orElseThrow();
        assertThat(live.getClaimToken()).isEqualTo(replacement);
        assertThat(live.getTerminal()).isNull();
        assertThat(live.getReplanWarnings()).isNull();
    }

    private long createPreflightRun(long owner, PlanningStrategyType type) {
        var runs = new PlanningRunService(repository, profiles, clock, provider, type);
        runs.setPlans(plans);
        return tx.execute(status -> runs.create(owner, WEEK, "replan-review", REPLAN).runId());
    }

    private void pollPreflight(PlanningStrategy strategy) {
        var poller = new PlanningWorker(worker, provider, clock, java.util.List.of(strategy),
                mock(TraceRecorder.class));
        try {
            poller.poll();
        } finally {
            poller.shutdown();
        }
    }

    private void assertPreflightDidNotPublish(long owner, long plan, long base, long run, String status,
            String outcome) {
        var result = service.get(owner, run);
        assertThat(result.status()).isEqualTo(status);
        assertThat(result.replanOutcome()).isEqualTo(outcome);
        assertThat(result.revisionId()).isNull();
        assertThat(jdbc.queryForObject(REVISION_COUNT, Long.class, owner)).isEqualTo(1);
        assertThat(jdbc.queryForObject(ACTIVE_BY_PLAN, Long.class, plan)).isEqualTo(base);
        assertThat(jdbc.queryForObject(DRAFT_BY_PLAN, Long.class, plan)).isNull();
    }
}
