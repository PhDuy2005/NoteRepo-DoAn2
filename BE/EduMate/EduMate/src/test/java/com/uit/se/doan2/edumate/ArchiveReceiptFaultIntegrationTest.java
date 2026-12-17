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

import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService;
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
class ArchiveReceiptFaultIntegrationTest {
    private static final String INSERT_INTO = "insert into";
    private static final String INPUT_VERSION = "\"input-0\"";
    private static final String CONFIRMATION_FINGERPRINT = "confirmationFingerprint";
    private static final String AUTHORIZATION = "Authorization";
    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired ArchivePreparationService service;
    @Autowired CourseService courses;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository receiptRepository;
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
    void failureAtReceiptSaveRollsBackAllMutations() {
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
            long history = session(owner, plans.get(0), bases.get(0), task, now.minusSeconds(7200), true, now);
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
            var draftIds = prep.revisions().stream().map(ArchivePreparationService.Revision::revisionId).toList();
            long pinnedBefore
                    = jdbc.queryForObject("select count(*) from plan_session where owner_id=? and pinned=true"
                    , Long.class, owner);
            for (String boundary : List.of("task", "receipt")) {
                org.mockito.Mockito.reset(taskArchive, receiptRepository);
                if (boundary.equals("task")) {
                    org.mockito.Mockito.doAnswer(invocation -> {
                        invocation.callRealMethod();
                        throw new IllegalStateException("injected task failure");
                    }).when(taskArchive).archiveUnfinished(org.mockito.ArgumentMatchers.eq(owner),
                            org.mockito.ArgumentMatchers.eq(course), org.mockito.ArgumentMatchers.any());
                } else {
                    org.mockito.Mockito.doAnswer(invocation -> {
                        entityManager.persist(invocation.getArgument(0));
                        entityManager.flush();
                        throw new IllegalStateException("injected receipt failure");
                    }).when(receiptRepository).save(org.mockito.ArgumentMatchers.any());
                }
                assertThatThrownBy(()
                    -> service.archiveAndApply(owner, course, INPUT_VERSION, "fault-" + boundary, command))
                        .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("injected " + boundary + " failure");
            assertThat(jdbc.queryForList(
                    "select active_revision_id from weekly_study_plan where owner_id=? order by id"
                    , Long.class, owner))
                    .isEqualTo(bases);
            assertThat(jdbc.queryForList(
                    "select draft_revision_id from weekly_study_plan where owner_id=? order by id"
                    , Long.class, owner))
                    .isEqualTo(draftIds);
            assertThat(jdbc.queryForList(
                    "select state from plan_revision where owner_id=? and revision_no=1 order by plan_id"
                    , String.class, owner))
                    .containsExactly("ACTIVE", "ACTIVE");
            assertThat(jdbc.queryForList(
                    "select state from plan_revision where owner_id=? and revision_no=2 order by plan_id"
                    , String.class, owner))
                    .containsExactly("DRAFT", "DRAFT");
            assertThat(jdbc.queryForObject(
                    "select count(*) from plan_session where owner_id=? and pinned=true"
                    , Long.class, owner))
                    .isEqualTo(pinnedBefore);
            assertThat(jdbc.queryForObject(
                    "select input_version from student_profile where user_id=?"
                    , Long.class, owner))
                    .isZero();
            assertThat(jdbc.queryForObject(
                    "select archived_at from course where id=?"
                    , java.sql.Timestamp.class, course))
                    .isNull();
            assertThat(jdbc.queryForObject(
                    "select archived_at from academic_task where id=?"
                    , java.sql.Timestamp.class, task))
                    .isNull();
            assertThat(jdbc.queryForObject(
                    "select count(*) from command_receipt where owner_id=? and operation='COURSE_ARCHIVE_APPLY'"
                    , Integer.class, owner))
                    .isZero();
            assertThat(jdbc.queryForObject(
                    "select count(*) from plan_session where owner_id=? and logical_session_id=? and pinned=true"
                    , Long.class, owner, history))
                    .isEqualTo(2);
            }
        } finally {
            org.mockito.Mockito.reset(receiptRepository, taskArchive);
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
}
