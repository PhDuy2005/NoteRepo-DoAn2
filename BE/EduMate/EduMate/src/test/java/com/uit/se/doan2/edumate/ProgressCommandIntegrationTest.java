package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService;
import com.uit.se.doan2.edumate.profile.repository.CommandReceiptRepository;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;
import com.uit.se.doan2.edumate.progress.service.CheckInInput;
import com.uit.se.doan2.edumate.progress.service.CheckInReceipt;
import com.uit.se.doan2.edumate.progress.service.CheckInService;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressFinalizer;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressService;

@SpringBootTest(properties = {"edumate.planning.worker-enabled=false",
    "edumate.progress.finalization-enabled=true", "edumate.progress.finalization-interval-ms=3600000",
    "edumate.planning.archive-apply-enabled=true", "edumate.course.archive-impact.task=INTEGRATED",
    "edumate.course.archive-impact.session=INTEGRATED"})
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class ProgressCommandIntegrationTest {
    private static final LocalDate WEEK = LocalDate.of(2026, 12, 14);
    private static final Instant FIRST_START = Instant.parse("2026-12-14T09:00:00Z");
    private static final Instant WEEK_END = Instant.parse("2026-12-20T17:00:00Z");
    private static final String INSERT = "INSERT INTO";
    private static final String ERROR_CODE = "code";
    private static final CheckInInput COMPLETE = new CheckInInput(SessionOutcome.COMPLETED, null, null, null);
    private static final CheckInInput PARTIAL = new CheckInInput(SessionOutcome.PARTIALLY_COMPLETED, 12, 30, null);
    private static final CheckInInput MISSED = new CheckInInput(SessionOutcome.MISSED, null, null, " Lý do ");

    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired CheckInService checkIns;
    @Autowired WeeklyProgressService progress;
    @Autowired WeeklyProgressFinalizer finalizer;
    @Autowired ArchivePreparationService archive;
    @Autowired CourseService courses;
    @Autowired ObjectMapper mapper;
    @Autowired TransactionTemplate tx;
    @MockitoBean Clock clock;
    @MockitoSpyBean CommandReceiptRepository receipts;

    @Test
    void creditsOnceCapsEffortAndPersistsClosedSnapshot() {
        var fixture = setup(55);
        long first = allocation(fixture, "09:00:00", "09:30:00");
        long second = allocation(fixture, "10:00:00", "10:30:00");
        long third = allocation(fixture, "11:00:00", "11:30:00");
        long capped = allocation(fixture, "12:00:00", "12:30:00");
        long unreported = allocation(fixture, "13:00:00", "13:30:00");
        when(clock.instant()).thenReturn(FIRST_START);
        var complete = record(fixture, first, "one", COMPLETE);
        assertThat(complete.remainingAfter()).isEqualTo(25);
        assertThat(progress.read(fixture.owner(), WEEK).completionRate()).isNull();
        assertThat(progress.read(fixture.owner(), WEEK).actualMinutes()).isEqualTo(30);

        when(clock.instant()).thenReturn(Instant.parse("2026-12-14T12:00:00Z"));
        var partial = record(fixture, second, "two", PARTIAL);
        assertThat(partial.remainingBefore()).isEqualTo(25);
        assertThat(partial.remainingAfter()).isEqualTo(13);
        assertThat(partial.reportedRemainingMinutes()).isEqualTo(30);
        assertThat(record(fixture, second, "two-retry", PARTIAL)).isEqualTo(partial);
        assertThat(record(fixture, third, "three", MISSED).remainingAfter()).isEqualTo(13);
        var cappedReceipt = record(fixture, capped, "four", COMPLETE);
        assertThat(cappedReceipt.creditedMinutes()).isEqualTo(13);
        assertThat(cappedReceipt.actualMinutes()).isEqualTo(30);
        assertThat(cappedReceipt.remainingAfter()).isZero();
        assertThat(cappedReceipt.inputVersion()).isEqualTo(4L);
        assertThat(jdbc.queryForObject("SELECT completed_at FROM academic_task WHERE id=?",
                java.sql.Timestamp.class, fixture.task())).isNotNull();

        var live = progress.read(fixture.owner(), WEEK);
        assertThat(live.eligibleSessionCount()).isEqualTo(3);
        assertThat(live.completionRate()).isEqualTo(1.0 / 3);
        assertThat(live.plannedMinutes()).isEqualTo(150);
        assertThat(live.replanSuggested()).isTrue();
        when(clock.instant()).thenReturn(WEEK_END);
        finalizer.finalizeWeeks();
        finalizer.finalizeWeeks();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM weekly_progress_snapshot WHERE plan_id=?",
                Long.class, fixture.plan())).isEqualTo(1L);
        var closed = progress.read(fixture.owner(), WEEK);
        assertThat(closed.finalized()).isTrue();
        assertThat(closed.asOf()).isEqualTo(WEEK_END);
        assertThat(closed.eligibleSessionCount()).isEqualTo(5);
        assertThat(closed.completionRate()).isEqualTo(0.4);
        assertThat(closed.ledgerVersion()).isEqualTo(4L);
        assertThat(closed.actualMinutes()).isEqualTo(72);
        assertThat(closed.partialActualMinutes()).isEqualTo(12);
        assertThat(closed.missedCount()).isEqualTo(1);
        long course = jdbc.queryForObject("SELECT course_id FROM academic_task WHERE id=?", Long.class, fixture.task());
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(fixture.owner(), course).body();
        var archived = courses.archive(fixture.owner(), course, "\"input-4\"", "archive-closed-week",
                Map.of("confirm", true, "confirmationFingerprint", impact.confirmationFingerprint()));
        assertThat(archived.status()).isEqualTo(200);
        em.flush();
        em.clear();
        assertThat(progress.read(fixture.owner(), WEEK)).isEqualTo(closed);
        assertThat(record(fixture, first, "one", COMPLETE)).isEqualTo(complete);
        assertThatThrownBy(() -> record(fixture, unreported, "late", COMPLETE))
                .isInstanceOf(AppException.class).extracting(ERROR_CODE).isEqualTo("WEEK_CLOSED");
        when(clock.instant()).thenReturn(WEEK_END.minusSeconds(1));
        assertThatThrownBy(() -> record(fixture, unreported, "clock-correction", COMPLETE))
                .isInstanceOf(AppException.class).extracting(ERROR_CODE).isEqualTo("WEEK_CLOSED");
    }

    @Test
    void inputDoesNotCoerceDecimalsOrNumericStringsToMinutes() {
        assertThatThrownBy(() -> CheckInInput.parse(mapper.readTree("""
                {"outcome":"PARTIALLY_COMPLETED","actualMinutes":12.5}
                """))).isInstanceOf(AppException.class).extracting(ERROR_CODE).isEqualTo("VALIDATION_FAILED");
        assertThatThrownBy(() -> CheckInInput.parse(mapper.readTree("""
                {"outcome":"PARTIALLY_COMPLETED","reportedRemainingMinutes":"30"}
                """))).isInstanceOf(AppException.class).extracting(ERROR_CODE).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failureWritingReceiptRollsBackTaskLedgerAndBothVersions() {
        var seeded = tx.execute(status -> {
            var fixture = setup(25);
            return new Seeded(fixture, allocation(fixture, "09:00:00", "09:30:00"));
        });
        var fixture = seeded.fixture();
        try {
            when(clock.instant()).thenReturn(FIRST_START);
            doAnswer(invocation -> {
                receipts.saveAndFlush(invocation.getArgument(0));
                throw new IllegalStateException("forced receipt failure");
            }).when(receipts).save(any());
            assertThatThrownBy(() -> record(fixture, seeded.logicalId(), "rollback", COMPLETE))
                    .isInstanceOf(IllegalStateException.class).hasMessage("forced receipt failure");
            assertThat(jdbc.queryForObject("SELECT remaining_minutes FROM academic_task WHERE id=?",
                    Integer.class, fixture.task())).isEqualTo(25);
            assertThat(jdbc.queryForObject("SELECT completed_at FROM academic_task WHERE id=?",
                    java.sql.Timestamp.class, fixture.task())).isNull();
            assertThat(jdbc.queryForMap("SELECT input_version,ledger_version FROM student_profile WHERE user_id=?",
                    fixture.owner())).containsEntry("input_version", 0L).containsEntry("ledger_version", 0L);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM session_check_in WHERE owner_id=?",
                    Long.class, fixture.owner())).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM command_receipt WHERE owner_id=?",
                    Long.class, fixture.owner())).isZero();
        } finally {
            tx.executeWithoutResult(status -> cleanup(fixture.owner()));
        }
    }

    @Test
    void historicalArchivedAllocationCanRecordValidatedActualWithoutUnarchiving() {
        var fixture = setup(55);
        long logical = allocation(fixture, "09:00:00", "09:30:00");
        jdbc.update("UPDATE academic_task SET archived_at='2026-12-14 10:00:00' WHERE id=?", fixture.task());
        when(clock.instant()).thenReturn(Instant.parse("2026-12-14T11:00:00Z"));
        var receipt = record(fixture, logical, "archived", PARTIAL);
        assertThat(receipt.remainingAfter()).isEqualTo(43);
        assertThat(jdbc.queryForObject("SELECT archived_at FROM academic_task WHERE id=?",
                java.sql.Timestamp.class, fixture.task())).isNotNull();
        assertThatThrownBy(() -> record(fixture, logical, "archived", MISSED))
                .isInstanceOf(AppException.class).extracting(ERROR_CODE).isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void courseArchivePublishesRevisionWhileKeepingCheckInAndClosedWeekHistory() {
        var fixture = setup(55);
        long logical = allocation(fixture, "09:00:00", "09:30:00");
        allocation(fixture, "12:00:00", "12:30:00");
        when(clock.instant()).thenReturn(Instant.parse("2026-12-14T11:00:00Z"));
        var checkIn = record(fixture, logical, "before-archive", PARTIAL);
        long course = jdbc.queryForObject("SELECT course_id FROM academic_task WHERE id=?", Long.class, fixture.task());
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(fixture.owner(), course).body();
        String match = "\"input-1\"";
        var prepared = archive.prepare(fixture.owner(), course, match,
                Map.of("confirmationFingerprint", impact.confirmationFingerprint()));
        var command = new ArchivePreparationService.Confirmation(
                true, impact.confirmationFingerprint(), prepared.revisions());
        archive.archiveAndApply(fixture.owner(), course, match, "archive-with-check-in", command);
        em.flush();
        em.clear();
        long newRevision = prepared.revisions().getFirst().revisionId();
        assertThat(jdbc.queryForObject("SELECT active_revision_id FROM weekly_study_plan WHERE id=?",
                Long.class, fixture.plan())).isEqualTo(newRevision);
        assertThat(jdbc.queryForList("SELECT logical_session_id FROM plan_session WHERE revision_id=?",
                Long.class, newRevision)).containsExactly(logical);
        assertThat(jdbc.queryForObject("""
                SELECT ps.revision_id FROM session_check_in sci
                JOIN plan_session ps ON ps.id=sci.executed_allocation_id
                WHERE sci.owner_id=?
                """, Long.class, fixture.owner())).isEqualTo(fixture.revision());
        assertThat(jdbc.queryForObject("SELECT archived_at FROM course WHERE id=?",
                java.sql.Timestamp.class, course)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT remaining_minutes FROM academic_task WHERE id=?",
                Integer.class, fixture.task())).isEqualTo(43);
        assertThat(record(fixture, logical, "after-archive-replay", PARTIAL)).isEqualTo(checkIn);

        when(clock.instant()).thenReturn(WEEK_END);
        finalizer.finalizeWeeks();
        var closed = progress.read(fixture.owner(), WEEK);
        assertThat(closed.finalized()).isTrue();
        assertThat(closed.eligibleSessionCount()).isEqualTo(1);
        assertThat(closed.plannedMinutes()).isEqualTo(30);
        assertThat(closed.partialActualMinutes()).isEqualTo(12);
        assertThat(closed.ledgerVersion()).isEqualTo(1L);
        em.flush();
        em.clear();
        assertThat(progress.read(fixture.owner(), WEEK)).isEqualTo(closed);
    }

    private CheckInReceipt record(
            Fixture fixture, long logical, String key, CheckInInput input) {
        var target = new CheckInService.Target(fixture.owner(), fixture.plan(), fixture.revision(), logical);
        return checkIns.record(target, "\"" + fixture.revision() + "\"", key, input);
    }

    private record Fixture(long owner, long task, long plan, long revision) {}

    private record Seeded(Fixture fixture, long logicalId) {}

    private void cleanup(long owner) {
        jdbc.update("DELETE FROM command_receipt WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM session_check_in WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM weekly_progress_snapshot WHERE owner_id=?", owner);
        jdbc.update("UPDATE weekly_study_plan SET active_revision_id=null WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM plan_session WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM plan_revision WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM study_session WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM weekly_study_plan WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM academic_task WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM course WHERE owner_id=?", owner);
        jdbc.update("DELETE FROM student_profile WHERE user_id=?", owner);
        jdbc.update("DELETE FROM app_user WHERE id=?", owner);
    }

    private Fixture setup(int minutes) {
        jdbc.update("""
                INSERT INTO app_user(username,password_hash,enabled,token_version,created_at,updated_at)
                VALUES (?,'fixture',true,0,NOW(),NOW())
                """, "sim-w8-" + UUID.randomUUID());
        long owner = lastId();
        jdbc.update("""
                INSERT INTO student_profile(user_id,full_name,zone_id,target_session_minutes,
                  max_daily_minutes,preferred_period,input_version,created_at,updated_at)
                VALUES (?,'Simulated learner','Asia/Ho_Chi_Minh',60,240,'ANY',0,NOW(),NOW())
                """, owner);
        jdbc.update(INSERT + " course(owner_id,name,color) VALUES (?,'Simulated course','#4765BC')", owner);
        long course = lastId();
        jdbc.update("""
                INSERT INTO academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,
                  remaining_minutes,importance_tenths) VALUES (?,?,'Simulated task','OTHER','2026-12-22',?,?,10)
                """, owner, course, minutes, minutes);
        long task = lastId();
        jdbc.update("""
                INSERT INTO weekly_study_plan(owner_id,week_start,next_revision_no,created_at,updated_at)
                VALUES (?,?,2,NOW(),NOW())
                """, owner, WEEK);
        long plan = lastId();
        jdbc.update("""
                INSERT INTO plan_revision(owner_id,plan_id,revision_no,state,source,input_version,
                  cutoff_at,created_at,applied_at,rules_version,zone_id)
                VALUES (?,?,1,'ACTIVE','GENERATE',0,'2026-12-14 08:00:00','2026-12-14 08:00:00',
                  '2026-12-14 08:00:00','v1','Asia/Ho_Chi_Minh')
                """, owner, plan);
        long revision = lastId();
        jdbc.update("UPDATE weekly_study_plan SET active_revision_id=? WHERE id=?", revision, plan);
        return new Fixture(owner, task, plan, revision);
    }

    private long allocation(Fixture fixture, String start, String end) {
        jdbc.update(INSERT + " study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())",
                fixture.owner(), fixture.plan());
        long logical = lastId();
        jdbc.update("""
                INSERT INTO plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,end_at,
                  pinned,source,created_at) VALUES (?,?,?,?,?,?,?,false,'RULE_BASED',NOW())
                """, fixture.owner(), fixture.plan(), fixture.revision(), logical, fixture.task(),
                "2026-12-14 " + start, "2026-12-14 " + end);
        return logical;
    }

    private long lastId() {
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}
