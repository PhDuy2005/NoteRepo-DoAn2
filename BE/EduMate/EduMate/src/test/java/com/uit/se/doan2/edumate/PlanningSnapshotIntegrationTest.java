package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.service.PlanningSnapshotService;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningSnapshotIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired Environment environment;
    @Autowired PlanningSnapshotService snapshots;
    @Autowired CourseService courses;
    @Autowired PlanSessionRepository planSessions;
    @Autowired PlatformTransactionManager transactionManager;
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

    @Test void realActiveSessionsProtectReserveAndBlockArchive() throws Exception {
        try (var connection = jdbc.getDataSource().getConnection()) {
            IsolatedTestDatasource.verify(System.getenv("DB_URL"), environment.getProperty("spring.datasource.url"),
                    connection.getMetaData().getURL(), connection.getCatalog());
        }
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        LocalDate week = LocalDate.ofInstant(now, ZoneId.of("Asia/Ho_Chi_Minh")).with(DayOfWeek.MONDAY);
        String username = "w5-" + UUID.randomUUID();
        jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at) "
                + "values(?,?,true,0,?,?)",
                username, "test", ts(now), ts(now));
        long owner = lastId();
        jdbc.update("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,max_daily_minutes,"
                + "preferred_period,input_version,created_at,updated_at) "
                + "values(?,?,'Asia/Ho_Chi_Minh',60,240,'MORNING',0,?,?)", owner, "Test", ts(now), ts(now));
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Test course");
        long course = lastId();
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
                + "remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,120,120,30)",
                owner, course, "Test task", ts(now.plus(Duration.ofDays(20))));
        long task = lastId();
        assertThat(((CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body()).blocked()).isFalse();
        long active = plan(owner, week, now);
        long other = plan(owner, week.plusWeeks(1), now);
        long history = session(owner, active, task, now.minusSeconds(7200), now.minusSeconds(3600), now);
        assertThat(planSessions.findById(history).orElseThrow().getEndAt()).isEqualTo(now.minusSeconds(3600));
        assertThat(((CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body()).blocked()).isFalse();
        long ongoing = session(owner, active, task, now.minusSeconds(600), now.plusSeconds(3000), now);
        Instant next = week.plusWeeks(1).atTime(10, 0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
        session(owner, other, task, next, next.plusSeconds(3600), now);
        var result = snapshots.assemble(owner, week);
        assertThat(result.snapshot().protectedAllocations()).hasSize(2);
        assertThat(result.snapshot().tasks().get(0).reservedOtherWeeksMinutes()).isEqualTo(60);
        assertThat(result.snapshot().tasks().get(0).remainingMinutes()).isEqualTo(120);
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body();
        assertThat(impact.blocked()).isTrue();
        assertThat(impact.affectedSessionIds()).contains(ongoing).doesNotContain(history);
        assertThatThrownBy(() -> courses.archive(owner, course, "\"input-0\"", "w5-archive",
                Map.of("confirm", true, "confirmationFingerprint", impact.confirmationFingerprint())))
                .isInstanceOf(com.uit.se.doan2.edumate.common.error.AppException.class)
                .hasMessageContaining("ARCHIVE_CONFIRMATION_REQUIRED");
        assertThat(jdbc.queryForObject("select archived_at from course where id=?", LocalDateTime.class, course))
                .isNull();
        assertThat(jdbc.queryForObject("select remaining_minutes from academic_task where id=?", Integer.class, task))
                .isEqualTo(120);
    }

    @Test
    void profileMutationWaitsForSnapshotOwnerLock() throws Exception {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        long owner = committedOwner(now);
        var snapshotReady = new CountDownLatch(1);
        var releaseSnapshot = new CountDownLatch(1);
        var mutationStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
            independent().executeWithoutResult(status -> {
                jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Reservation");
                long course = lastId();
                jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths) "
                        + "values(?,?,?,'OTHER',?,120,120,30)",
                        owner, course, "Task", ts(now.plus(Duration.ofDays(20))));
                long task = lastId();
                long other = plan(owner, LocalDate.parse("2026-12-21"), now);
                Instant start = Instant.parse("2026-12-22T03:00:00Z");
                session(owner, other, task, start, start.plusSeconds(3600), now);
            });
            var first = executor.submit(() -> independent().execute(status -> {
                var result = snapshots.assemble(owner, LocalDate.parse("2026-12-14"));
                snapshotReady.countDown();
                await(releaseSnapshot);
                return result;
            }));
            assertThat(snapshotReady.await(10, TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> independent().execute(status -> {
                mutationStarted.countDown();
                return jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
            }));
            assertThat(mutationStarted.await(10, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> second.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            releaseSnapshot.countDown();
            var captured = first.get(10, TimeUnit.SECONDS);
            assertThat(captured.inputVersion()).isZero();
            assertThat(captured.snapshot().tasks().get(0).reservedOtherWeeksMinutes()).isEqualTo(60);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(1);
            Long currentVersion = independent().execute(status -> jdbc.queryForObject(
                    "select input_version from student_profile where user_id=?", Long.class, owner));
                assertThat(currentVersion).isEqualTo(1L);
            } finally {
                releaseSnapshot.countDown();
                executor.shutdownNow();
                executor.awaitTermination(10, TimeUnit.SECONDS);
            }
        } finally {
            cleanupOwner(owner);
        }
    }

    @Test
    void confirmationRechecksClockAfterPreview() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        long owner = committedOwner(now);
        try {
            long[] ids = independent().execute(status -> {
                jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Boundary");
                long course = lastId();
                jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths) "
                        + "values(?,?,?,'OTHER',?,60,60,30)", owner, course, "Task", ts(now.plusSeconds(86400)));
                long task = lastId();
                long plan = plan(owner, LocalDate.parse("2026-12-14"), now);
                long allocation = session(owner, plan, task, now.minusSeconds(1800), now.plusSeconds(1800), now);
                return new long[] {course, task, allocation};
            });
            Instant persistedEnd = independent().execute(status ->
                    planSessions.findById(ids[2]).orElseThrow().getEndAt());
            assertThat(persistedEnd).isEqualTo(now.plusSeconds(1800));
            var preview = independent().execute(status ->
                    (CourseService.ArchiveImpact) courses.archiveImpact(owner, ids[0]).body());
            assertThat(preview.blocked()).isTrue();
            when(clock.instant()).thenReturn(now.plusSeconds(1800));
            assertThatThrownBy(() -> independent().execute(status -> courses.archive(owner, ids[0],
                    "\"input-0\"", "clock-boundary", Map.of("confirm", true,
                            "confirmationFingerprint", preview.confirmationFingerprint()))))
                    .isInstanceOf(com.uit.se.doan2.edumate.common.error.AppException.class)
                    .hasMessageContaining("ARCHIVE_CONFIRMATION_REQUIRED");
            var updated = independent().execute(status ->
                    (CourseService.ArchiveImpact) courses.archiveImpact(owner, ids[0]).body());
            assertThat(updated.blocked()).isFalse();
            assertThat(updated.affectedSessionIds()).isEmpty();
            assertThat(updated.confirmationFingerprint()).isNotEqualTo(preview.confirmationFingerprint());
        } finally {
            cleanupOwner(owner);
        }
    }

    private TransactionTemplate independent() {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transaction;
    }

    private long committedOwner(Instant now) {
        return independent().execute(status -> {
            jdbc.update("insert into app_user(username,password_hash,enabled,token_version,created_at,updated_at) "
                    + "values(?,?,true,0,?,?)", "w5-" + UUID.randomUUID(), "test", ts(now), ts(now));
            long owner = lastId();
            jdbc.update("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,"
                    + "max_daily_minutes,preferred_period,input_version,created_at,updated_at) "
                    + "values(?,?,'Asia/Ho_Chi_Minh',60,240,'MORNING',0,?,?)", owner, "Test", ts(now), ts(now));
            return owner;
        });
    }

    private void cleanupOwner(long owner) {
        independent().executeWithoutResult(status -> {
            jdbc.update("update weekly_study_plan set active_revision_id=null,draft_revision_id=null where owner_id=?",
                    owner);
            jdbc.update("delete from plan_session where owner_id=?", owner);
            jdbc.update("delete from study_session where owner_id=?", owner);
            jdbc.update("delete from plan_revision where owner_id=?", owner);
            jdbc.update("delete from weekly_study_plan where owner_id=?", owner);
            jdbc.update("delete from academic_task where owner_id=?", owner);
            jdbc.update("delete from course where owner_id=?", owner);
            jdbc.update("delete from student_profile where user_id=?", owner);
            jdbc.update("delete from app_user where id=?", owner);
        });
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for test latch");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
    private long plan(long owner, LocalDate week, Instant now) {
        jdbc.update("insert into weekly_study_plan(owner_id,week_start,created_at,updated_at) values(?,?,?,?)",
                owner, week, ts(now), ts(now));
        long plan = lastId();
        jdbc.update("insert into plan_revision(owner_id,plan_id,revision_no,state,source,input_version,"
                + "rules_version,zone_id,cutoff_at,created_at) "
                + "values(?,?,1,'ACTIVE','MANUAL_ACTIVE',0,'W5-1','Asia/Ho_Chi_Minh',?,?)",
                owner, plan, ts(now), ts(now));
        long revision = lastId();
        jdbc.update("update weekly_study_plan set active_revision_id=? where id=?", revision, plan);
        return plan;
    }
    private long session(long owner, long plan, long task, Instant start, Instant end, Instant now) {
        long revision = jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                Long.class, plan);
        jdbc.update("insert into study_session(owner_id,plan_id,created_at) values(?,?,?)", owner, plan, ts(now));
        long logical = lastId();
        jdbc.update("insert into plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,"
                + "end_at,pinned,source,created_at) values(?,?,?,?,?,?,?,false,'MANUAL',?)",
                owner, plan, revision, logical, task, ts(start), ts(end), ts(now));
        return lastId();
    }
    private long lastId() {
        return jdbc.queryForObject("select last_insert_id()", Long.class);
    }
    private static LocalDateTime ts(Instant value) {
        return LocalDateTime.ofInstant(value, ZoneOffset.UTC);
    }
}
