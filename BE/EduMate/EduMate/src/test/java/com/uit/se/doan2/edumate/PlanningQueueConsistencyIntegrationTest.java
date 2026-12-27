package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.common.error.GlobalExceptionHandler;
import com.uit.se.doan2.edumate.planning.repository.PlanningRunRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
class PlanningQueueConsistencyIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    private static final String QUEUED = "QUEUED";
    private static final String QUEUE_FULL = "PLANNING_QUEUE_FULL";
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired PlanningRunService service;
    @Autowired PlanningRunRepository runs;
    @Autowired TransactionTemplate tx;
    @MockitoBean Clock clock;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "queue_consistency_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "queue-consistency-password-123");
    }

    private long owner() {
        var stamp = Timestamp.from(NOW);
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                + " values(?,?,true,0,?,?)", "queue-" + UUID.randomUUID(), "test", stamp, stamp);
        long id = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,"
                + "max_daily_minutes,preferred_period,input_version,created_at,updated_at)"
                + " values(?,?,'UTC',60,240,'MORNING',0,?,?)", id, "Simulated", stamp, stamp);
        GenerateTaskFixture.seed(jdbc, id, NOW.plusSeconds(864000));
        return id;
    }

    private void insertRun(long owner, String key) {
        var stamp = Timestamp.from(NOW);
        jdbc.update("insert into planning_run(owner_id,week_start,idempotency_key,status,"
                + "deadline_at,created_at,updated_at)"
                + " values(?,?,?,'QUEUED',?,?,?)", owner, WEEK, key,
                Timestamp.from(NOW.plusSeconds(60)), stamp, stamp);
    }

    private void waitForQueueLock() throws InterruptedException {
        waitForQueueLocks(1);
    }

    private void waitForQueueLocks(int expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waits = jdbc.queryForObject("select count(*) from performance_schema.data_lock_waits w join "
                    + "performance_schema.data_locks l on l.engine_lock_id=w.requesting_engine_lock_id "
                    + "where l.object_schema=database() and l.object_name='planning_queue_lock'", Integer.class);
            if (waits != null && waits >= expected) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("No queue lock wait observed");
    }

    @Test
    void twoOwnersCompeteForLastQueueSlot() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        long existing = owner();
        long first = owner();
        long second = owner();
        try {
            long baseline = jdbc.queryForObject("select count(*) from planning_run"
                    + " where status in ('QUEUED','RUNNING')", Long.class);
            assertThat(baseline).isLessThan(99);
            for (int i = 0; i < 99 - baseline; i++) {
                insertRun(existing, "last-slot-" + i);
            }
            try (var connection = dataSource.getConnection(); var executor = Executors.newFixedThreadPool(2)) {
                connection.setAutoCommit(false);
                try (var lock = connection.prepareStatement(
                        "select id from planning_queue_lock where id=1 for update")) {
                    lock.executeQuery().close();
                }
                var a = executor.submit(() -> admit(first));
                var b = executor.submit(() -> admit(second));
                waitForQueueLocks(2);
                connection.commit();
                assertThat(java.util.List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)))
                        .containsExactlyInAnyOrder(QUEUED, QUEUE_FULL);
            }
            assertThat(jdbc.queryForObject("select count(*) from planning_run"
                    + " where status in ('QUEUED','RUNNING')", Long.class)).isEqualTo(100);
        } finally {
            jdbc.update("delete from planning_run where owner_id in (?,?,?)", existing, first, second);
            jdbc.update("delete from academic_task where owner_id in (?,?,?)", existing, first, second);
            jdbc.update("delete from course where owner_id in (?,?,?)", existing, first, second);
            jdbc.update("delete from student_profile where user_id in (?,?,?)", existing, first, second);
            jdbc.update("delete from app_user where id in (?,?,?)", existing, first, second);
        }
    }

    private String admit(long owner) {
        try {
            return service.create(owner, WEEK, "last-slot").status();
        } catch (AppException ex) {
            return ex.getCode();
        }
    }

    @Test
    void queueAdmissionSeesCommitAfterItsSnapshotAndReplayRemainsAvailable() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        long existing = owner();
        long contender = owner();
        long other = owner();
        try {
            long baseline = jdbc.queryForObject(
                    "select count(*) from planning_run where status in ('QUEUED','RUNNING')", Long.class);
            assertThat(baseline).isLessThan(99);
            for (int i = 0; i < 99 - baseline; i++) {
                insertRun(existing, "existing-" + i);
            }
            try (var connection = dataSource.getConnection(); var executor = Executors.newFixedThreadPool(2)) {
                connection.setAutoCommit(false);
                try (var lock = connection.prepareStatement(
                        "select id from planning_queue_lock where id=1 for update")) {
                    lock.executeQuery().close();
                }
                var attempt = executor.submit(() -> {
                    try {
                        service.create(contender, WEEK, "contender");
                        return "accepted";
                    } catch (AppException ex) {
                        return ex.getCode();
                    }
                });
                var secondAttempt = executor.submit(() -> {
                    try {
                        service.create(other, WEEK, "other-contender");
                        return "accepted";
                    } catch (AppException ex) {
                        return ex.getCode();
                    }
                });
                waitForQueueLock();
                try (var insert = connection.prepareStatement("insert into planning_run(owner_id,week_start,"
                        + "idempotency_key,status,deadline_at,created_at,updated_at) values(?,?,?,'QUEUED',?,?,?)")) {
                    insert.setLong(1, existing);
                    insert.setObject(2, WEEK);
                    insert.setString(3, "hundredth");
                    insert.setTimestamp(4, Timestamp.from(NOW.plusSeconds(60)));
                    insert.setTimestamp(5, Timestamp.from(NOW));
                    insert.setTimestamp(6, Timestamp.from(NOW));
                    insert.executeUpdate();
                }
                connection.commit();
                assertThat(attempt.get(20, TimeUnit.SECONDS)).isEqualTo(QUEUE_FULL);
                assertThat(secondAttempt.get(20, TimeUnit.SECONDS)).isEqualTo(QUEUE_FULL);
            }
            assertThat(service.create(existing, WEEK, "existing-0").runId()).isPositive();
            assertThatThrownBy(() -> service.create(contender, WEEK, "full"))
                    .isInstanceOf(AppException.class).satisfies(error -> {
                        var response = new GlobalExceptionHandler().applicationError(
                                (AppException) error, new MockHttpServletRequest());
                        assertThat(response.getStatusCode().value()).isEqualTo(429);
                        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("5");
                    });
            jdbc.update("update planning_run set status='FAILED' where owner_id=?"
                    + " and idempotency_key='hundredth'", existing);
            assertThat(service.create(contender, WEEK, "after-terminal").status()).isEqualTo(QUEUED);
            assertThat(jdbc.queryForObject("select count(*) from planning_run"
                    + " where status in ('QUEUED','RUNNING')", Long.class))
                    .isEqualTo(100);
        } finally {
            jdbc.update("delete from planning_run where owner_id in (?,?,?)", existing, contender, other);
            jdbc.update("delete from academic_task where owner_id in (?,?,?)", existing, contender, other);
            jdbc.update("delete from course where owner_id in (?,?,?)", existing, contender, other);
            jdbc.update("delete from student_profile where user_id in (?,?,?)", existing, contender, other);
            jdbc.update("delete from app_user where id in (?,?,?)", existing, contender, other);
        }
    }

    @Test
    void expiredQueuedRunDoesNotUseTheLastLiveSlot() {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        long existing = owner();
        long contender = owner();
        long other = owner();
        try {
            long expired = service.create(existing, WEEK, "will-expire").runId();
            jdbc.update("update planning_run set deadline_at=? where id=?",
                    Timestamp.from(NOW.minusSeconds(1)), expired);
            Long live = jdbc.queryForObject("select count(*) from planning_run where status in"
                    + " ('QUEUED','RUNNING') and deadline_at>?", Long.class, Timestamp.from(NOW));
            for (long i = live; i < 99; i++) {
                insertRun(existing, "live-" + i);
            }
            assertThat(service.create(contender, WEEK, "last-live-slot").status()).isEqualTo(QUEUED);
            assertThat(service.get(existing, expired).status()).isEqualTo(QUEUED);
            assertThatThrownBy(() -> service.create(other, WEEK, "no-slot"))
                    .isInstanceOfSatisfying(AppException.class, failure -> assertThat(failure.getCode())
                            .isEqualTo(QUEUE_FULL));
        } finally {
            cleanOwners(existing, contender);
            cleanOwners(other, other);
        }
    }

    @Test
    void enqueueWaitsForWorkerClaimThenObservesCommittedState() throws Exception {
        when(clock.instant()).thenReturn(NOW);
        when(clock.withZone(org.mockito.ArgumentMatchers.any())).thenReturn(Clock.fixed(NOW, ZoneOffset.UTC));
        long existing = owner();
        long contender = owner();
        var claimed = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try {
            long run = service.create(existing, WEEK, "claim").runId();
            try (var executor = Executors.newFixedThreadPool(2)) {
                var worker = executor.submit(() -> tx.execute(status -> {
                    int count = runs.claim(run, UUID.randomUUID().toString(), NOW.plusSeconds(60), NOW);
                    claimed.countDown();
                    try {
                        if (!release.await(20, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("claim barrier timed out");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(ex);
                    }
                    return count;
                }));
                assertThat(claimed.await(10, TimeUnit.SECONDS)).isTrue();
                var enqueue = executor.submit(() -> service.create(contender, WEEK, "during-claim"));
                waitForRunLock();
                assertThat(enqueue.isDone()).isFalse();
                release.countDown();
                assertThat(worker.get(20, TimeUnit.SECONDS)).isEqualTo(1);
                assertThat(enqueue.get(20, TimeUnit.SECONDS).status()).isEqualTo(QUEUED);
            }
        } finally {
            release.countDown();
            cleanOwners(existing, contender);
        }
    }

    private void cleanOwners(long existing, long contender) {
        jdbc.update("delete from planning_run where owner_id in (?,?)", existing, contender);
        jdbc.update("delete from academic_task where owner_id in (?,?)", existing, contender);
        jdbc.update("delete from course where owner_id in (?,?)", existing, contender);
        jdbc.update("delete from student_profile where user_id in (?,?)", existing, contender);
        jdbc.update("delete from app_user where id in (?,?)", existing, contender);
    }

    private void waitForRunLock() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Integer waits = jdbc.queryForObject("select count(*) from performance_schema.data_lock_waits w join "
                    + "performance_schema.data_locks l on l.engine_lock_id=w.requesting_engine_lock_id "
                    + "where l.object_schema=database() and l.object_name='planning_run'", Integer.class);
            if (waits != null && waits > 0) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("No run lock wait observed");
    }
}
