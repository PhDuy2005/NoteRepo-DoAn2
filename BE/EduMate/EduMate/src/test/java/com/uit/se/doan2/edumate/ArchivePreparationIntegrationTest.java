package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;

@SpringBootTest(
        properties = {
            "edumate.planning.worker-enabled=false",
            "edumate.planning.archive-apply-enabled=true",
            "edumate.course.archive-impact.task=INTEGRATED",
            "edumate.course.archive-impact.session=INTEGRATED"
        })
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class ArchivePreparationIntegrationTest {
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    private static final String ERROR_CODE = "$.error.code";
    private static final String IF_MATCH = "If-Match";
    private static final String INSERT_INTO = "insert into";
    private static final String INPUT_VERSION = "\"input-0\"";
    private static final String CONFIRMATION_FINGERPRINT = "confirmationFingerprint";
    private static final String AUTHORIZATION = "Authorization";

    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired tools.jackson.databind.ObjectMapper mapper;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired ArchivePreparationService service;
    @Autowired com.uit.se.doan2.edumate.planning.service.ReplanSignals replanSignals;
    @Autowired PlanningCommandService commands;
    @Autowired com.uit.se.doan2.edumate.planning.service.PlanningQueryService summaryQueries;
    @Autowired CourseService courses;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.task.service.TaskCourseArchiveCommand taskArchive;

    @Autowired
    com.uit.se.doan2.edumate.planning.repository.PlanningSessionImpactRepository impactSessions;

    @MockitoBean Clock clock;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        r.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        r.add("BOOTSTRAP_ADMIN_USERNAME", () -> "archive_prep_admin_disabled");
        r.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "archive-prep-password-123");
    }

    static LocalDateTime timestamp(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    long insertId() {
        return jdbc.queryForObject("select last_insert_id()", Long.class);
    }

    long session(
            long owner,
            long plan,
            long revision,
            long task,
            Instant start,
            boolean pin,
            Instant now) {
        jdbc.update(
                "insert into study_session(owner_id,plan_id,created_at) values(?,?,?)",
                owner,
                plan,
                timestamp(now));
        long logical = insertId();
        jdbc.update(
                INSERT_INTO
                    + " plan_session(owner_id,plan_id,revision_id,logical_session_id,"
                        + "task_id,start_at,end_at,pinned,source,created_at)"
                    + " values(?,?,?,?,?,?,?,?,?,?)",
                owner,
                plan,
                revision,
                logical,
                task,
                timestamp(start),
                timestamp(start.plusSeconds(3600)),
                pin,
                "MANUAL",
                timestamp(now));
        return logical;
    }

    @Test
    void preparesAllWeeksAndAppliesAtomicallyWithReplay() throws Exception {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        var ts = timestamp(now);
    jdbc.update(
        INSERT_INTO
            + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
            + " values(?,?,true,0,?,?)",
        "archive-test-" + UUID.randomUUID(),
        "test",
        ts,
        ts);
        long owner = insertId();
        jdbc.update(
                INSERT_INTO
                    + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                    + " values(?,?,'UTC',60,240,'MORNING',0,?,?)",
                owner,
                "Test",
                ts,
                ts);
        jdbc.update(
                "insert into course(owner_id,name,color) values(?,?,'#4765BC')", owner, "Course");
        long course = insertId();
        jdbc.update(
                INSERT_INTO
                    + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                    + " values(?,?,?,'OTHER',?,120,120,30)",
                owner,
                course,
                "Task",
                timestamp(now.plusSeconds(8640000)));
        long task = insertId();
        var bases = new ArrayList<Long>();
        var plans = new ArrayList<Long>();
        for (int i = 0; i < 2; i++) {
      jdbc.update(
          INSERT_INTO
              + " weekly_study_plan(owner_id,week_start,next_revision_no,created_at,updated_at)"
              + " values(?,?,2,?,?)",
          owner,
          java.sql.Date.valueOf(LocalDate.of(2026, 12, 14).plusWeeks(i * 3L)),
          ts,
          ts);
            long plan = insertId();
            plans.add(plan);
            jdbc.update(
                    INSERT_INTO
                        + " plan_revision(owner_id,plan_id,revision_no,state,source,input_"
                        + "version,cutoff_at,created_at,applied_at,rules_version,zone_id)"
                        + " values(?,?,1,'ACTIVE','GENERATE',0,?,?,?,'W5-1','UTC')",
                    owner,
                    plan,
                    ts,
                    ts,
                    ts);
            long revision = insertId();
            bases.add(revision);
            jdbc.update(
                    "update weekly_study_plan set active_revision_id=? where id=?", revision, plan);
            session(
                    owner,
                    plan,
                    revision,
                    task,
                    now.plusSeconds(86400L + i * 3 * 604800L),
                    true,
                    now);
        }
    jdbc.update(
        "insert into busy_block(owner_id,title,kind,local_date,start_minute,end_minute,"
            + "created_at,updated_at,replan_one_off_create_version) "
            + "values(?,'Simulated signal','ONE_OFF','2026-12-20',1380,1410,?,?,1)",
        owner,
        ts,
        ts);
        var signalsBefore = replanSignals.capture(owner, LocalDate.of(2026, 12, 14), plans.get(0),
                java.time.ZoneOffset.UTC, now);
        assertThat(signalsBefore).hasSize(1);
        long history =
                session(owner, plans.get(0), bases.get(0), task, now.minusSeconds(7200), true, now);
        long historyAllocation = jdbc.queryForObject(
                "select id from plan_session where revision_id=? and logical_session_id=?",
                Long.class, bases.get(0), history);
    jdbc.update(
        "update plan_session set source='AI', reason_facts=? where id=?", "{}", historyAllocation);
    String auditDetails =
        mapper.writeValueAsString(
            Map.of(
                "operation",
                "EDIT",
                "revisionId",
                bases.get(0),
                "confirmationFingerprint",
                "a".repeat(64),
                "conflicts",
                List.of(
                    Map.of(
                        "blockId",
                        42,
                        "startAt",
                        now.minusSeconds(7200).toString(),
                        "endAt",
                        now.minusSeconds(3600).toString()))));
    jdbc.update(
        "insert into"
            + " manual_override_audit(owner_id,actor_id,allocation_id,action,details_json,created_at)"
            + " values(?,?,?,'SESSION_BUSY_OVERRIDE',?,?)",
        owner,
        owner,
        historyAllocation,
        auditDetails,
        ts);
        em.clear();
        assertThat(
                        impactSessions.activeForCourse(owner, course).stream()
                                .filter(row -> row.getLogicalSessionId() == history)
                                .map(row -> row.getStartAt())
                                .toList())
                .containsExactly(now.minusSeconds(7200));
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body();
        var prep =
                service.prepare(
                        owner,
                        course,
                        INPUT_VERSION,
                        Map.of(CONFIRMATION_FINGERPRINT, impact.confirmationFingerprint()));
        em.flush();
        em.clear();
        assertThat(prep.revisions()).hasSize(2);
        assertThat(
                        service.prepare(
                                owner,
                                course,
                                INPUT_VERSION,
                                Map.of(
                                        CONFIRMATION_FINGERPRINT,
                                        impact.confirmationFingerprint())))
                .isEqualTo(prep);
        assertThat(
                        jdbc.queryForObject(
                                "select archived_at from course where id=?",
                                java.sql.Timestamp.class,
                                course))
                .isNull();
        assertThat(
                        jdbc.queryForObject(
                                "select archived_at from academic_task where id=?",
                                java.sql.Timestamp.class,
                                task))
                .isNull();
        assertThat(
                        jdbc.queryForList(
                                "select active_revision_id from weekly_study_plan where owner_id=?"
                                        + " order by id",
                                Long.class,
                                owner))
                .isEqualTo(bases);
        assertThat(
                        jdbc.queryForList(
                                "select logical_session_id from plan_session where revision_id=?",
                                Long.class,
                                prep.revisions().get(0).revisionId()))
                .as(
                        "history %s, prep %s, all %s",
                        history,
                        prep,
                        jdbc.queryForList(
                                "select id,revision_id,logical_session_id,start_at from"
                                        + " plan_session where owner_id=?",
                                owner))
                .contains(history);
        assertThat(
                        jdbc.queryForObject(
                                "select count(*) from plan_session where revision_id=?",
                                Integer.class,
                                prep.revisions().get(1).revisionId()))
                .isZero();
        var first = prep.revisions().get(0);
    var copiedHistory =
        jdbc.queryForMap(
            "select override_origin_allocation_id, explanation_origin_revision_id, source,"
                + " reason_facts from plan_session where revision_id=? and logical_session_id=?",
            first.revisionId(),
            history);
    assertThat(((Number) copiedHistory.get("override_origin_allocation_id")).longValue())
        .isEqualTo(historyAllocation);
    assertThat(((Number) copiedHistory.get("explanation_origin_revision_id")).longValue())
        .isEqualTo(bases.get(0));
    assertThat(copiedHistory.get("source")).isEqualTo("AI");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from manual_override_audit where owner_id=?",
                Integer.class,
                owner))
        .isEqualTo(1);
        assertThatThrownBy(
                        () ->
                                commands.apply(
                                        owner,
                                        first.planId(),
                                        first.revisionId(),
                                        INPUT_VERSION,
                                        "ordinary"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("ARCHIVE_CONFIRMATION_REQUIRED");
        var command =
                new ArchivePreparationService.Confirmation(
                        true, impact.confirmationFingerprint(), prep.revisions());
        var incomplete =
                new ArchivePreparationService.Confirmation(
                        true, impact.confirmationFingerprint(), List.of(first));
        assertThatThrownBy(
                        () ->
                                service.archiveAndApply(
                                        owner, course, INPUT_VERSION, "incomplete", incomplete))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("ARCHIVE_IMPACT_STALE");
        when(clock.instant()).thenReturn(now.plusSeconds(86400));
        assertThatThrownBy(
                        () ->
                                service.archiveAndApply(
                                        owner, course, INPUT_VERSION, "ongoing", command))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("ARCHIVE_BLOCKED");
        when(clock.instant()).thenReturn(now);
        var receipt = service.archiveAndApply(owner, course, INPUT_VERSION, "archive-key", command);
        em.flush();
        em.clear();
        var empty = prep.revisions().get(1);
        var view = (com.uit.se.doan2.edumate.planning.service.PlanningQueryService.Revision)
                summaryQueries.revision(owner, empty.planId(), empty.revisionId()).body();
        E30SummaryEvidence.record("archive", java.util.Arrays.asList(owner, empty.planId(), empty.revisionId(),
                view.revisionId(), view.state(), view.sessions().size(), view.weeklyStrategySummary()));
        assertThat(view.revisionId()).isEqualTo(empty.revisionId());
        assertThat(view.sessions()).isEmpty();
        assertThat(view.weeklyStrategySummary()).isNull();
        assertThat(receipt.inputVersion()).isEqualTo(1);
        assertThat(replanSignals.capture(owner, LocalDate.of(2026, 12, 14), plans.get(0),
                java.time.ZoneOffset.UTC, now)).isEqualTo(signalsBefore);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from weekly_replan_signal_ack where owner_id=?",
                Integer.class,
                owner))
        .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "select archived_at from course where id=?",
                                java.sql.Timestamp.class,
                                course))
                .isNotNull();
        assertThat(service.archiveAndApply(owner, course, INPUT_VERSION, "archive-key", command))
                .isEqualTo(receipt);
        var mismatch =
                new ArchivePreparationService.Confirmation(
                        false, impact.confirmationFingerprint(), prep.revisions());
        assertThatThrownBy(
                        () ->
                                service.archiveAndApply(
                                        owner, course, INPUT_VERSION, "archive-key", mismatch))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("IDEMPOTENCY_CONFLICT");
    }

    @Test
    @Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void failureDuringTaskArchiveRollsBackBothWeeksAndReceipt() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        var ts = timestamp(now);
    jdbc.update(
        INSERT_INTO
            + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
            + " values(?,?,true,0,?,?)",
        "arb-" + UUID.randomUUID(),
        "test",
        ts,
        ts);
        long owner = insertId();
        try {
            jdbc.update(
                    INSERT_INTO
                        + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                        + " values(?,?,'UTC',60,240,'MORNING',0,?,?)",
                    owner,
                    "Test",
                    ts,
                    ts);
            jdbc.update(
                    "insert into course(owner_id,name,color) values(?,?,'#4765BC')",
                    owner,
                    "Course");
            long course = insertId();
            jdbc.update(
                    INSERT_INTO
                        + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                        + " values(?,?,?,'OTHER',?,120,120,30)",
                    owner,
                    course,
                    "Task",
                    timestamp(now.plusSeconds(8640000)));
            long task = insertId();
            var bases = new ArrayList<Long>();
            var plans = new ArrayList<Long>();
            for (int i = 0; i < 2; i++) {
        jdbc.update(
            INSERT_INTO
                + " weekly_study_plan(owner_id,week_start,next_revision_no,created_at,updated_at)"
                + " values(?,?,2,?,?)",
            owner,
            java.sql.Date.valueOf(LocalDate.of(2026, 12, 14).plusWeeks(i * 3L)),
            ts,
            ts);
                long plan = insertId();
                plans.add(plan);
                jdbc.update(
                        INSERT_INTO
                            + " plan_revision(owner_id,plan_id,revision_no,state,source,input_"
                        + "version,cutoff_at,created_at,applied_at,rules_version,zone_id)"
                            + " values(?,?,1,'ACTIVE','GENERATE',0,?,?,?,'W5-1','UTC')",
                        owner,
                        plan,
                        ts,
                        ts,
                        ts);
                long revision = insertId();
                bases.add(revision);
                jdbc.update(
                        "update weekly_study_plan set active_revision_id=? where id=?",
                        revision,
                        plan);
                session(
                        owner,
                        plan,
                        revision,
                        task,
                        now.plusSeconds(86400L + i * 3 * 604800L),
                        true,
                        now);
            }
            var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body();
            var prep =
                    service.prepare(
                            owner,
                            course,
                            INPUT_VERSION,
                            Map.of(CONFIRMATION_FINGERPRINT, impact.confirmationFingerprint()));
            var command =
                    new ArchivePreparationService.Confirmation(
                            true, impact.confirmationFingerprint(), prep.revisions());
            org.mockito.Mockito.doThrow(new IllegalStateException("injected failure"))
                    .when(taskArchive)
                    .archiveUnfinished(
                            org.mockito.ArgumentMatchers.eq(owner),
                            org.mockito.ArgumentMatchers.eq(course),
                            org.mockito.ArgumentMatchers.any());
            assertThatThrownBy(
                            () ->
                                    service.archiveAndApply(
                                            owner, course, INPUT_VERSION, "rollback-key", command))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("injected failure");
            assertThat(
                            jdbc.queryForList(
                                    "select active_revision_id from weekly_study_plan where"
                                            + " owner_id=? order by id",
                                    Long.class,
                                    owner))
                    .isEqualTo(bases);
            assertThat(
                            jdbc.queryForList(
                                    "select state from plan_revision where owner_id=? and"
                                            + " revision_no=1 order by plan_id",
                                    String.class,
                                    owner))
                    .containsExactly("ACTIVE", "ACTIVE");
            assertThat(
                            jdbc.queryForObject(
                                    "select input_version from student_profile where user_id=?",
                                    Long.class,
                                    owner))
                    .isZero();
            assertThat(
                            jdbc.queryForObject(
                                    "select archived_at from course where id=?",
                                    java.sql.Timestamp.class,
                                    course))
                    .isNull();
            assertThat(
                            jdbc.queryForObject(
                                    "select archived_at from academic_task where id=?",
                                    java.sql.Timestamp.class,
                                    task))
                    .isNull();
            assertThat(
                            jdbc.queryForObject(
                                    "select count(*) from command_receipt where owner_id=? and"
                                            + " operation='COURSE_ARCHIVE_APPLY'",
                                    Integer.class,
                                    owner))
                    .isZero();
            org.mockito.Mockito.reset(taskArchive);
            var firstInside = new java.util.concurrent.CountDownLatch(1);
            var releaseFirst = new java.util.concurrent.CountDownLatch(1);
            org.mockito.Mockito.doAnswer(
                            invocation -> {
                                firstInside.countDown();
                                if (!releaseFirst.await(
                                        15, java.util.concurrent.TimeUnit.SECONDS)) {
                                    throw new IllegalStateException("test barrier timeout");
                                }
                                return invocation.callRealMethod();
                            })
                    .when(taskArchive)
                    .archiveUnfinished(
                            org.mockito.ArgumentMatchers.eq(owner),
                            org.mockito.ArgumentMatchers.eq(course),
                            org.mockito.ArgumentMatchers.any());
            try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            try {
                java.util.concurrent.Callable<ArchivePreparationService.ArchiveReceipt> submit =
                        () ->
                                service.archiveAndApply(
                                        owner, course, INPUT_VERSION, "concurrent-key", command);
                var first = pool.submit(submit);
                assertThat(firstInside.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                var second = pool.submit(submit);
                boolean observedLockWait = false;
                long deadline =
                        System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
                while (System.nanoTime() < deadline) {
                    Integer waits =
                            jdbc.queryForObject(
                                    "select count(*) from performance_schema.data_lock_waits w join"
                                        + " performance_schema.data_locks l on"
                                        + " l.engine_lock_id=w.requesting_engine_lock_id where"
                                        + " l.object_schema=database() and"
                                        + " l.object_name=\"student_profile\"",
                                    Integer.class);
                    if (waits != null && waits > 0) {
                        observedLockWait = true;
                        break;
                    }
                    Thread.sleep(25);
                }
                assertThat(observedLockWait)
                        .as("second transaction must wait on an InnoDB lock")
                        .isTrue();
                releaseFirst.countDown();
                assertThat(first.get(20, java.util.concurrent.TimeUnit.SECONDS))
                        .isEqualTo(second.get(20, java.util.concurrent.TimeUnit.SECONDS));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new AssertionError(ex);
            } catch (java.util.concurrent.ExecutionException
                    | java.util.concurrent.TimeoutException ex) {
                throw new AssertionError(ex);
            } finally {
                releaseFirst.countDown();
                pool.shutdownNow();
            }
            }
            assertThat(
                            jdbc.queryForObject(
                                    "select input_version from student_profile where user_id=?",
                                    Long.class,
                                    owner))
                    .isEqualTo(1);
            assertThat(
                            jdbc.queryForObject(
                                    "select count(*) from command_receipt where owner_id=? and"
                                            + " operation='COURSE_ARCHIVE_APPLY'",
                                    Integer.class,
                                    owner))
                    .isEqualTo(1);
            assertThat(
                            jdbc.queryForList(
                                    "select active_revision_id from weekly_study_plan where"
                                            + " owner_id=? order by id",
                                    Long.class,
                                    owner))
                    .containsExactlyElementsOf(
                            prep.revisions().stream()
                                    .map(ArchivePreparationService.Revision::revisionId)
                                    .toList());
        } finally {
            org.mockito.Mockito.reset(taskArchive);
            jdbc.update("delete from command_receipt where owner_id=?", owner);
            jdbc.update(
                    "update weekly_study_plan set active_revision_id=null,draft_revision_id=null"
                            + " where owner_id=?",
                    owner);
            jdbc.update("delete from plan_session where owner_id=?", owner);
            jdbc.update(
                    "delete from plan_revision where owner_id=? and base_active_revision_id is not"
                            + " null",
                    owner);
            jdbc.update("delete from plan_revision where owner_id=?", owner);
            jdbc.update("delete from study_session where owner_id=?", owner);
            jdbc.update("delete from weekly_study_plan where owner_id=?", owner);
            jdbc.update("delete from academic_task where owner_id=?", owner);
            jdbc.update("delete from course where owner_id=?", owner);
            jdbc.update("delete from student_profile where user_id=?", owner);
            jdbc.update("delete from app_user where id=?", owner);
        }
    }

    @Test
    void httpArchiveWorkflowRequiresAuthenticationAndUsesWireContract() throws Exception {
        Instant now = Instant.now();
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        String username = "arhttp_" + UUID.randomUUID().toString().substring(0, 12);
        String password = "archive-http-password-123";
        var post =
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/courses/1/archive-plan-drafts")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{}");
        mvc.perform(post)
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isUnauthorized());
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/auth/register")
                                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                .content(
                                        mapper.writeValueAsString(
                                                Map.of(
                                                        "username",
                                                        username,
                                                        "password",
                                                        password,
                                                        "confirmPassword",
                                                        password))))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isCreated());
        var login =
                mvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/auth/login")
                                        .contentType(
                                                org.springframework.http.MediaType.APPLICATION_JSON)
                                        .content(
                                                mapper.writeValueAsString(
                                                        Map.of(
                                                                "username",
                                                                username,
                                                                "password",
                                                                password))))
                        .andExpect(
                                org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                        .status()
                                        .isOk())
                        .andReturn();
        String auth =
                "Bearer "
                        + mapper.readTree(login.getResponse().getContentAsString())
                                .path("data")
                                .path("accessToken")
                                .asText();
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/profile")
                                .header(AUTHORIZATION, auth)
                                .header(IDEMPOTENCY_KEY, "profile")
                                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                .content("{\"fullName\":\"Archive test\"}"))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isCreated());
        String commandPath = "/api/v1/plans/1/revisions/1/apply";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(commandPath)
                        .header(AUTHORIZATION, auth).header(IDEMPOTENCY_KEY, "headers"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                        .isPreconditionRequired())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(ERROR_CODE)
                        .value("PRECONDITION_REQUIRED"));
        for (String invalid : List.of("input-1", "\"input--1\"", "\"input-01\"",
                "\"input-9223372036854775808\"")) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(commandPath)
                            .header(AUTHORIZATION, auth).header(IDEMPOTENCY_KEY, "headers")
                            .header(IF_MATCH, invalid))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                            .isBadRequest())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .jsonPath(ERROR_CODE)
                            .value("VALIDATION_FAILED"));
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(commandPath)
                        .header(AUTHORIZATION, auth).header(IDEMPOTENCY_KEY, "headers")
                        .header(IF_MATCH, "\"input-9223372036854775807\""))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(ERROR_CODE)
                        .value("RESOURCE_NOT_FOUND"));
        var created =
                mvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .post("/api/v1/courses")
                                        .header(AUTHORIZATION, auth)
                                        .header(IDEMPOTENCY_KEY, "course")
                                        .contentType(
                                                org.springframework.http.MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Course\",\"color\":\"#4765BC\"}"))
                        .andExpect(
                                org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                        .status()
                                        .isCreated())
                        .andReturn();
        long id =
                mapper.readTree(created.getResponse().getContentAsString())
                        .path("data")
                        .path("id")
                        .asLong();
        String base = "/api/v1/courses/" + id;
        var impact =
                mvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .get(base + "/archive-impact")
                                        .header(AUTHORIZATION, auth))
                        .andExpect(
                                org.springframework.test.web.servlet.result.MockMvcResultMatchers
                                        .status()
                                        .isOk())
                        .andReturn();
        String fingerprint =
                mapper.readTree(impact.getResponse().getContentAsString())
                        .path("data")
                        .path(CONFIRMATION_FINGERPRINT)
                        .asText();
        var body = mapper.writeValueAsString(Map.of(CONFIRMATION_FINGERPRINT, fingerprint));
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        base + "/archive-plan-drafts")
                                .header(AUTHORIZATION, auth)
                                .header(IF_MATCH, "\"input-1\"")
                                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isOk())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$.data.revisions")
                                .isEmpty());
        var confirm =
                mapper.writeValueAsString(
                        Map.of(
                                "confirmed",
                                true,
                                CONFIRMATION_FINGERPRINT,
                                fingerprint,
                                "revisions",
                                List.of()));
        String archivePath = base + "/archive-and-apply";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(archivePath)
                        .header(AUTHORIZATION, auth).header(IDEMPOTENCY_KEY, "archive-headers")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(confirm))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                        .isPreconditionRequired())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath(ERROR_CODE).value("PRECONDITION_REQUIRED"));
        for (String invalid : List.of("input-1", "\"input--1\"", "\"input-01\"",
                "\"input-9223372036854775808\"")) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(archivePath)
                            .header(AUTHORIZATION, auth).header(IDEMPOTENCY_KEY, "archive-headers")
                            .header(IF_MATCH, invalid)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(confirm))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                            .isBadRequest())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .jsonPath(ERROR_CODE).value("VALIDATION_FAILED"));
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(archivePath)
                        .header(AUTHORIZATION, auth).header(IDEMPOTENCY_KEY, "archive-headers")
                        .header(IF_MATCH, "\"input-9223372036854775807\"")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(confirm))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath(ERROR_CODE).value("ARCHIVE_IMPACT_STALE"));
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        base + "/archive-and-apply")
                                .header(AUTHORIZATION, auth)
                                .header(IF_MATCH, "\"input-1\"")
                                .header(IDEMPOTENCY_KEY, "http-archive")
                                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                .content(confirm))
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                                .isOk())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                        "$.data.course.archivedAt")
                                .isNotEmpty());
    }

    @Test
    @Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentInputEditAndArchiveAreSerialized() throws Exception {
        forcedOrder(false);
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void archiveFirstMakesEditPreconditionStale() throws Exception {
        forcedOrder(true);
    }

    void forcedOrder(boolean archiveFirst) throws Exception {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        var ts = timestamp(now);
    jdbc.update(
        INSERT_INTO
            + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
            + " values(?,?,true,0,?,?)",
        "race-" + UUID.randomUUID(),
        "test",
        ts,
        ts);
        long owner = insertId();
        try {
            jdbc.update(
                    INSERT_INTO
                        + " student_profile(user_id,full_name,zone_id,target_session_"
                        + "minutes,max_daily_minutes,preferred_period,input_version,created_"
                        + "at,updated_at)"
                        + " values(?,?,'UTC',60,240,'MORNING',0,?,?)",
                    owner,
                    "Test",
                    ts,
                    ts);
            jdbc.update(
                    "insert into course(owner_id,name,color) values(?,?,'#4765BC')",
                    owner,
                    "Course");
            long course = insertId();
            jdbc.update(
                    INSERT_INTO
                        + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                        + " values(?,?,?,'OTHER',?,120,120,30)",
                    owner,
                    course,
                    "Task",
                    timestamp(now.plusSeconds(8640000)));
            long task = insertId();
            var bases = new ArrayList<Long>();
            for (int i = 0; i < 2; i++) {
        jdbc.update(
            INSERT_INTO
                + " weekly_study_plan(owner_id,week_start,next_revision_no,created_at,updated_at)"
                + " values(?,?,2,?,?)",
            owner,
            java.sql.Date.valueOf(LocalDate.of(2026, 12, 14).plusWeeks(i * 3L)),
            ts,
            ts);
                long plan = insertId();
                jdbc.update(
                        INSERT_INTO
                            + " plan_revision(owner_id,plan_id,revision_no,state,source,input_"
                        + "version,cutoff_at,created_at,applied_at,rules_version,zone_id)"
                            + " values(?,?,1,'ACTIVE','GENERATE',0,?,?,?,'W5-1','UTC')",
                        owner,
                        plan,
                        ts,
                        ts,
                        ts);
                long base = insertId();
                bases.add(base);
                jdbc.update(
                        "update weekly_study_plan set active_revision_id=? where id=?", base, plan);
                session(
                        owner,
                        plan,
                        base,
                        task,
                        now.plusSeconds(86400L + i * 3 * 604800L),
                        true,
                        now);
            }
            var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body();
            var prep =
                    service.prepare(
                            owner,
                            course,
                            INPUT_VERSION,
                            Map.of(CONFIRMATION_FINGERPRINT, impact.confirmationFingerprint()));
            var command =
                    new ArchivePreparationService.Confirmation(
                            true, impact.confirmationFingerprint(), prep.revisions());
            forceConcurrentOrder(owner, course, command, archiveFirst);
            boolean archived = archiveFirst;
            assertThat(
                            jdbc.queryForObject(
                                    "select input_version from student_profile where user_id=?",
                                    Long.class,
                                    owner))
                    .isEqualTo(1);
            assertThat(
                            jdbc.queryForObject(
                                    "select count(*) from command_receipt where owner_id=? and"
                                            + " operation='COURSE_ARCHIVE_APPLY'",
                                    Integer.class,
                                    owner))
                    .isEqualTo(archived ? 1 : 0);
            var active =
                    jdbc.queryForList(
                            "select active_revision_id from weekly_study_plan where owner_id=?"
                                    + " order by id",
                            Long.class,
                            owner);
            assertThat(active)
                    .isEqualTo(
                            archived
                                    ? prep.revisions().stream()
                                            .map(ArchivePreparationService.Revision::revisionId)
                                            .toList()
                                    : bases);
            assertThat(
                            jdbc.queryForObject(
                                            "select archived_at from course where id=?",
                                            java.sql.Timestamp.class,
                                            course)
                                    != null)
                    .isEqualTo(archived);
        } finally {
            jdbc.update("delete from command_receipt where owner_id=?", owner);
            jdbc.update(
                    "update weekly_study_plan set active_revision_id=null,draft_revision_id=null"
                            + " where owner_id=?",
                    owner);
            jdbc.update("delete from plan_session where owner_id=?", owner);
            jdbc.update(
                    "delete from plan_revision where owner_id=? and base_active_revision_id is not"
                            + " null",
                    owner);
            jdbc.update("delete from plan_revision where owner_id=?", owner);
            jdbc.update("delete from study_session where owner_id=?", owner);
            jdbc.update("delete from weekly_study_plan where owner_id=?", owner);
            jdbc.update("delete from academic_task where owner_id=?", owner);
            jdbc.update("delete from course where owner_id=?", owner);
            jdbc.update("delete from student_profile where user_id=?", owner);
            jdbc.update("delete from app_user where id=?", owner);
        }
    }
    void forceConcurrentOrder(long owner, long course,
            ArchivePreparationService.Confirmation command, boolean archiveFirst) throws Exception {
            var entered = new java.util.concurrent.CountDownLatch(1);
            var release = new java.util.concurrent.CountDownLatch(1);
            org.mockito.Mockito.doAnswer(invocation -> {
                entered.countDown();
                if (!release.await(15, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IllegalStateException("barrier timeout");
                }
                return invocation.callRealMethod();
            }).when(taskArchive).archiveUnfinished(
                    org.mockito.ArgumentMatchers.eq(owner),
                    org.mockito.ArgumentMatchers.eq(course),
                    org.mockito.ArgumentMatchers.any());
            try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            try (var connection = jdbc.getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                if (!archiveFirst) {
          try (var statement =
              connection.prepareStatement(
                  "update student_profile set input_version=input_version+1 where user_id=?")) {
                        statement.setLong(1, owner);
                        statement.executeUpdate();
                    }
                }
                var confirm =
                        pool.submit(
                                () -> {
                                    try {
                                        service.archiveAndApply(
                                                owner, course, INPUT_VERSION, "edit-race", command);
                                        return true;
                                    } catch (AppException ex) {
                                        assertThat(ex.getCode()).isEqualTo("ARCHIVE_IMPACT_STALE");
                                        return false;
                                    }
                                });
                if (archiveFirst) {
                    assertThat(entered.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                }
                var edit = archiveFirst ? pool.submit(() -> jdbc.update(
                        "update student_profile set input_version=input_version+1"
                                + " where user_id=? and input_version=0", owner)) : null;
                boolean waited = false;
                long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
                while (System.nanoTime() < deadline) {
          Integer count =
              jdbc.queryForObject(
                  "select count(*) from performance_schema.data_lock_waits w join"
                      + " performance_schema.data_locks l on"
                      + " l.engine_lock_id=w.requesting_engine_lock_id where"
                      + " l.object_schema=database() and l.object_name='student_profile'",
                  Integer.class);
                    if (count != null && count > 0) {
                        waited = true;
                        break;
                    }
                    Thread.sleep(25);
                }
                assertThat(waited).as("contender waits on owner profile").isTrue();
                if (!archiveFirst) {
                    connection.commit();
                }
                release.countDown();
                assertThat(confirm.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(archiveFirst);
                if (archiveFirst) {
                    assertThat(edit.get(20, java.util.concurrent.TimeUnit.SECONDS)).isZero();
                }
            } finally {
                release.countDown();
                org.mockito.Mockito.reset(taskArchive);
                pool.shutdownNow();
            }
            }
    }

}
