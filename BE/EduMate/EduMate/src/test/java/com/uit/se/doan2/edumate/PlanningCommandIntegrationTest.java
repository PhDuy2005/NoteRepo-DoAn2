package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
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
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningCommandIntegrationTest {
    private static final String INPUT_VERSION = "\"input-0\"";

    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired PlanningRunService runs;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningCommandService commands;
    @MockitoBean Clock clock;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
            throw new IllegalStateException("Unsafe database");
        }
        r.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        r.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_command_admin_disabled");
        r.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "planning-command-password-123");
    }

    record Setup(long owner, long plan, long revision) {}

    Setup setup() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        when(clock.instant()).thenReturn(now);
        when(clock.withZone(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Clock.fixed(now, ZoneOffset.UTC));
        var ts = java.sql.Timestamp.from(now);
        jdbc.update(
                "insert into"
                    + " app_user(username,password_hash,enabled,token_version,created_at,updated_at)"
                    + " values(?,?,true,0,?,?)",
                "w6-apply-" + UUID.randomUUID(),
                "test",
                ts,
                ts);
        long owner = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(
                "insert into"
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
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update(
                "insert into"
                    + " academic_task(owner_id,course_id,title,type,deadline_at,"
                        + "estimated_minutes,remaining_minutes,importance_tenths)"
                    + " values(?,?,?,'OTHER',?,120,120,30)",
                owner,
                course,
                "Task",
                java.sql.Timestamp.from(now.plusSeconds(864000)));
        runs.create(owner, LocalDate.of(2026, 12, 14), "generate");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(
                claim, captured, new PlanningProvider.Result(fallback.allocations(), "RULE_BASED"));
        em.flush();
        em.clear();
        long plan =
                jdbc.queryForObject(
                        "select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long rev =
                jdbc.queryForObject(
                        "select draft_revision_id from weekly_study_plan where id=?",
                        Long.class,
                        plan);
        return new Setup(owner, plan, rev);
    }

    @Test
    void applyIsAtomicAndReplayBoundToKeyAndPayload() {
        var s = setup();
        var first = commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "apply-key");
        em.flush();
        em.clear();
        assertThat(
                        jdbc.queryForObject(
                                "select active_revision_id from weekly_study_plan where id=?",
                                Long.class,
                                s.plan()))
                .isEqualTo(s.revision());
        assertThat(
                        jdbc.queryForObject(
                                "select input_version from student_profile where user_id=?",
                                Long.class,
                                s.owner()))
                .isEqualTo(1);
        assertThat(commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "apply-key"))
                .isEqualTo(first);
        assertThatThrownBy(
                        () ->
                                commands.apply(
                                        s.owner(),
                                        s.plan(),
                                        s.revision() + 1,
                                        INPUT_VERSION,
                                        "apply-key"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void staleAndEmptyCandidatesRejectAndDiscardPreservesActive() {
        var s = setup();
        assertThatThrownBy(
                        () ->
                                commands.apply(
                                        s.owner(), s.plan(), s.revision(), "\"input-1\"", "stale"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("STALE_PLAN");
        jdbc.update("delete from plan_session where revision_id=?", s.revision());
        assertThatThrownBy(
                        () ->
                                commands.apply(
                                        s.owner(), s.plan(), s.revision(), INPUT_VERSION, "empty"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("EMPTY_DRAFT");
        commands.discard(s.owner(), s.plan(), s.revision(), INPUT_VERSION);
        em.flush();
        assertThat(
                        jdbc.queryForObject(
                                "select active_revision_id from weekly_study_plan where id=?",
                                Long.class,
                                s.plan()))
                .isNull();
        assertThat(
                        jdbc.queryForObject(
                                "select state from plan_revision where id=?",
                                String.class,
                                s.revision()))
                .isEqualTo("DISCARDED");
    }
}
