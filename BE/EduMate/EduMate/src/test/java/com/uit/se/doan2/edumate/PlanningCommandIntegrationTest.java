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
import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Input;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;
import com.uit.se.doan2.edumate.progress.domain.SessionOutcome;
import com.uit.se.doan2.edumate.progress.service.CheckInInput;
import com.uit.se.doan2.edumate.progress.service.CheckInService;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressReader;
import com.uit.se.doan2.edumate.progress.service.WeeklyProgressService;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningCommandIntegrationTest {
    private static final String SUPERSEDED = "SUPERSEDED";
    private static final String RULE_BASED = "RULE_BASED";
    private static final String DRAFT_QUERY = "select draft_revision_id from weekly_study_plan where id=?";
    private static final String ACTIVE_QUERY = "select active_revision_id from weekly_study_plan where id=?";
    private static final String STATE_QUERY = "select state from plan_revision where id=?";
    private static final String SESSION_COUNT_QUERY = "select count(*) from plan_session where revision_id=?";
    private static final String INPUT_VERSION = "\"input-0\"";

    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired PlanningRunService runs;
    @Autowired PlanningWorkerTransactions worker;
    @Autowired PlanningCommandService commands;
    @Autowired ManualSessionService manual;
    @Autowired PlanningQueryService queries;
    @Autowired CheckInService checkIns;
    @Autowired WeeklyProgressService progress;
    @Autowired WeeklyProgressReader progressReader;
    @Autowired org.springframework.transaction.support.TransactionTemplate fixtureTransactions;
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
                claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        em.flush();
        em.clear();
        long plan =
                jdbc.queryForObject(
                        "select id from weekly_study_plan where owner_id=?", Long.class, owner);
        long rev =
                jdbc.queryForObject(
                        DRAFT_QUERY,
                        Long.class,
                        plan);
        return new Setup(owner, plan, rev);
    }

    @Test
    void manualPastEditPreservesOriginalActiveSnapshotAndLogicalIdentity() {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "manual-base");
        var row = firstAllocation(s.revision());
        when(clock.instant()).thenReturn(row.end());
        var earlier = row.start().minusSeconds(1800);
        var result = manual.edit(s.owner(), s.plan(), s.revision(), row.logical(), match(s.revision()),
                "manual-past", Action.EDIT, new Input(null, earlier, row.end().minusSeconds(1800), null, null, null));
        em.flush();
        em.clear();
        assertThat(result.state()).isEqualTo("ACTIVE");
        assertThat(firstAllocation(s.revision())).isEqualTo(row);
        assertThat(firstAllocation(result.revisionId()).start()).isEqualTo(earlier);
        assertThat(firstAllocation(result.revisionId()).logical()).isEqualTo(row.logical());
        assertThat(jdbc.queryForObject("SELECT remaining_minutes FROM academic_task WHERE owner_id=?",
                Integer.class, s.owner())).isEqualTo(120);
    }

    @Test
    void rescheduledHistoricalSessionCreatesIndependentCheckInAndProgress() {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "f03-apply");
        var original = firstAllocation(s.revision());
        var historicalRow = jdbc.queryForMap("SELECT id,task_id,start_at,end_at,pinned FROM plan_session "
                + "WHERE revision_id=? AND logical_session_id=?", s.revision(), original.logical());
        when(clock.instant()).thenReturn(original.end());
        var movedStart = Instant.parse("2026-12-20T10:00:00Z");
        var movedEnd = movedStart.plusSeconds(1800);
        var result = manual.edit(s.owner(), s.plan(), s.revision(), original.logical(), match(s.revision()),
                "f03-move", Action.EDIT, new Input(null, movedStart, movedEnd, null, null, null));
        em.flush();
        em.clear();
        assertThat(firstAllocation(s.revision())).isEqualTo(original);
        assertThat(jdbc.queryForMap("SELECT id,task_id,start_at,end_at,pinned FROM plan_session "
                + "WHERE revision_id=? AND logical_session_id=?", s.revision(), original.logical()))
                .isEqualTo(historicalRow);
        long originalId = jdbc.queryForObject(
                "SELECT id FROM plan_session WHERE revision_id=? AND logical_session_id=?",
                Long.class, s.revision(), original.logical());
        var revision = (PlanningQueryService.Revision) queries.revision(
                s.owner(), s.plan(), result.revisionId()).body();
        var replacement = revision.sessions().stream().filter(a -> a.startAt().equals(movedStart))
                .findFirst().orElseThrow();
        assertThat(replacement.logicalSessionId()).isNotEqualTo(original.logical());
        assertThat(revision.sessions()).noneMatch(a -> a.logicalSessionId() == original.logical());
        assertThat(replacement.checkInEligible()).isFalse();
        assertThat(jdbc.queryForObject("SELECT remaining_minutes FROM academic_task WHERE owner_id=?",
                Integer.class, s.owner())).isEqualTo(120);
        var input = new CheckInInput(SessionOutcome.COMPLETED, null, null, null);
        var oldTarget = new CheckInService.Target(s.owner(), s.plan(), s.revision(), original.logical());
        var newTarget = new CheckInService.Target(
                s.owner(), s.plan(), result.revisionId(), replacement.logicalSessionId());
        assertThatThrownBy(() -> checkIns.record(oldTarget, match(s.revision()), "f03-old", input))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo("STALE_REVISION");
        assertThatThrownBy(() -> checkIns.record(newTarget, match(result.revisionId()), "f03-early", input))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo("INVALID_SESSION");
        when(clock.instant()).thenReturn(movedStart);
        var current = (PlanningQueryService.Revision) queries.revision(s.owner(), s.plan(), result.revisionId()).body();
        assertThat(current.sessions()).filteredOn(a -> a.logicalSessionId() == replacement.logicalSessionId())
                .singleElement().satisfies(a -> assertThat(a.checkInEligible()).isTrue());
        var receipt = checkIns.record(newTarget, match(result.revisionId()), "f03-new", input);
        assertThat(checkIns.record(newTarget, match(result.revisionId()), "f03-new", input)).isEqualTo(receipt);
        assertThat(receipt.remainingAfter()).isEqualTo(90);
        assertThat(jdbc.queryForObject("SELECT executed_allocation_id FROM session_check_in WHERE owner_id=?",
                Long.class, s.owner())).isEqualTo(replacement.allocationId());
        var snapshot = progressReader.snapshot(s.owner(), s.plan(), result.revisionId(),
                Instant.parse("2026-12-14T00:00:00Z"), Instant.parse("2026-12-21T00:00:00Z"), movedStart);
        assertThat(snapshot.plannedAllocations()).containsEntry(original.logical(), originalId)
                .containsEntry(replacement.logicalSessionId(), replacement.allocationId());
        assertThat(snapshot.facts().eligibleAllocations()).containsEntry(original.logical(), originalId)
                .doesNotContainKey(replacement.logicalSessionId());
        var beforeEnd = progress.read(s.owner(), LocalDate.of(2026, 12, 14));
        assertThat(beforeEnd.plannedMinutes()).isEqualTo(150);
        assertThat(beforeEnd.eligibleSessionCount()).isEqualTo(2);
        assertThat(beforeEnd.completedCount()).isZero();
        when(clock.instant()).thenReturn(movedEnd);
        var afterEnd = progress.read(s.owner(), LocalDate.of(2026, 12, 14));
        assertThat(afterEnd.plannedMinutes()).isEqualTo(150);
        assertThat(afterEnd.eligibleSessionCount()).isEqualTo(3);
        assertThat(afterEnd.completedCount()).isEqualTo(1);
        assertThat(afterEnd.completionRate()).isEqualTo(1.0 / 3);
        assertThat(afterEnd.missedCount()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM session_check_in WHERE owner_id=?",
                Long.class, s.owner())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT remaining_minutes FROM academic_task WHERE owner_id=?",
                Integer.class, s.owner())).isEqualTo(90);
    }

    @Test
    void futureRescheduleKeepsLogicalIdentity() {
        var s = setup();
        commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "f03-future-apply");
        var original = firstAllocation(s.revision());
        when(clock.instant()).thenReturn(original.start().minusSeconds(60));
        var movedStart = Instant.parse("2026-12-20T10:00:00Z");
        var result = manual.edit(s.owner(), s.plan(), s.revision(), original.logical(), match(s.revision()),
                "f03-future-move", Action.EDIT,
                new Input(null, movedStart, movedStart.plusSeconds(1800), null, null, null));
        var revision = (PlanningQueryService.Revision) queries.revision(
                s.owner(), s.plan(), result.revisionId()).body();
        assertThat(revision.sessions()).filteredOn(a -> a.startAt().equals(movedStart))
                .singleElement().satisfies(a -> assertThat(a.logicalSessionId()).isEqualTo(original.logical()));
    }

    @Test
    void manualOngoingAndPinnedSessionRequireProtection() {
        var s = setup();
        var row = firstAllocation(s.revision());
        when(clock.instant()).thenReturn(row.start().minusSeconds(60));
        var pin = manual.edit(s.owner(), s.plan(), s.revision(), row.logical(), match(s.revision()),
                "pin-draft", Action.EDIT, new Input(null, null, null, true, null, null));
        assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), pin.revisionId(), row.logical(),
                match(pin.revisionId()), "delete-pinned", Action.REMOVE, null))
                .isInstanceOf(AppException.class).hasMessageContaining("bỏ ghim");
        assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), pin.revisionId(), row.logical(),
                match(pin.revisionId()), "move-pinned", Action.EDIT,
                new Input(null, row.start().minusSeconds(60), row.end(), false, null, null)))
                .isInstanceOf(AppException.class).hasMessageContaining("bỏ ghim");
        var unpin = manual.edit(s.owner(), s.plan(), pin.revisionId(), row.logical(), match(pin.revisionId()),
                "unpin-draft", Action.EDIT, new Input(null, null, null, false, null, null));
        commands.apply(s.owner(), s.plan(), unpin.revisionId(), INPUT_VERSION, "apply-unpinned");
        when(clock.instant()).thenReturn(row.start());
        assertThatThrownBy(() -> manual.edit(s.owner(), s.plan(), unpin.revisionId(), row.logical(),
                match(unpin.revisionId()), "remove-ongoing", Action.REMOVE, null))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo("PROTECTED_SESSION");
    }

    private record AllocationFixture(long logical, Instant start, Instant end) {}

    private AllocationFixture firstAllocation(long revision) {
        em.flush();
        return jdbc.queryForObject("""
                SELECT logical_session_id,start_at,end_at FROM plan_session
                WHERE revision_id=? ORDER BY start_at,id LIMIT 1
                """, (rs, index) -> new AllocationFixture(rs.getLong(1),
                rs.getTimestamp(2).toInstant(), rs.getTimestamp(3).toInstant()), revision);
    }

    private static String match(long revision) {
        return "\"" + revision + "\"";
    }

    @Test
    void applyIsAtomicAndReplayBoundToKeyAndPayload() {
        var s = setup();
        var first = commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "apply-key");
        em.flush();
        em.clear();
        assertThat(
                        jdbc.queryForObject(
                                ACTIVE_QUERY,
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
    void replacingArchiveDraftStillRequiresExplicitApplyForNewDraft() {
        var s = setup();
        em.flush();
        jdbc.update("update plan_revision set summary_json=? where id=?",
                "{\"archivePreparation\":true}", s.revision());
        em.clear();
        assertThatThrownBy(() -> commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "archive"))
                .isInstanceOf(AppException.class).hasMessageContaining("ARCHIVE_CONFIRMATION_REQUIRED");
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "replace-archive");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject(STATE_QUERY, String.class, s.revision()))
                .isEqualTo(SUPERSEDED);
        assertThat(jdbc.queryForObject(ACTIVE_QUERY,
                Long.class, s.plan())).isNull();
    }

    @Test
    void failedRegenerationPreservesCurrentDraft() {
        var s = setup();
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "failed-regeneration");
        var claim = worker.claim();
        worker.fail(claim, "GENERATION_FAILED", null, null);
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject(DRAFT_QUERY,
                Long.class, s.plan())).isEqualTo(s.revision());
        assertThat(jdbc.queryForObject(STATE_QUERY,
                String.class, s.revision())).isEqualTo("DRAFT");
    }

    @Test
    void staleRegenerationPreservesCurrentDraft() {
        var s = setup();
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "stale-regeneration");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        em.flush();
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", s.owner());
        em.clear();
        worker.publish(claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject(DRAFT_QUERY,
                Long.class, s.plan())).isEqualTo(s.revision());
        assertThat(jdbc.queryForObject(STATE_QUERY,
                String.class, s.revision())).isEqualTo("DRAFT");
    }

    @Test
    void versionHeaderValidationRejectsInvalidAndAcceptsBoundarySyntax() {
        var s = setup();
        for (String invalid : new String[] {"input-0", "\"input--1\"", "\"input-00\"",
                "\"input-9223372036854775808\""}) {
            assertThatThrownBy(() -> commands.discard(s.owner(), s.plan(), s.revision(), invalid))
                    .isInstanceOf(AppException.class).hasMessageContaining("Invalid If-Match");
        }
        assertThatThrownBy(() -> commands.discard(s.owner(), s.plan(), s.revision(), null))
                .isInstanceOf(AppException.class).hasMessageContaining("If-Match required");
        assertThatThrownBy(() -> commands.discard(s.owner(), s.plan(), s.revision(),
                        "\"input-9223372036854775807\""))
                .isInstanceOf(AppException.class).hasMessageContaining("STALE_PLAN");
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void secondApplySupersedesFirstActiveRevision() {
        var s = fixtureTransactions.execute(status -> setup());
        long historicalRows = jdbc.queryForObject(
                SESSION_COUNT_QUERY, Long.class, s.revision());
        assertThat(historicalRows).isPositive();
        var firstReceipt = commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "first-apply");
        jdbc.update("update academic_task set estimated_minutes=5000,remaining_minutes=5000 where owner_id=?",
                s.owner());
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "second-replan", "REPLAN");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        long second = jdbc.queryForObject(
                DRAFT_QUERY, Long.class, s.plan());
        commands.apply(s.owner(), s.plan(), second, "\"input-1\"", "second-apply");
        assertThat(jdbc.queryForObject(STATE_QUERY,
                String.class, s.revision())).isEqualTo(SUPERSEDED);
        assertThat(jdbc.queryForObject(SESSION_COUNT_QUERY,
                Long.class, s.revision())).isEqualTo(historicalRows);
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where plan_id=? and state='ACTIVE'",
                Long.class, s.plan())).isEqualTo(1);
        assertThat(jdbc.queryForObject(ACTIVE_QUERY,
                Long.class, s.plan())).isEqualTo(second);
        assertThat(commands.apply(s.owner(), s.plan(), s.revision(), INPUT_VERSION, "first-apply"))
                .isEqualTo(firstReceipt);
        jdbc.update("update academic_task set estimated_minutes=120,remaining_minutes=120 where owner_id=?",
                s.owner());
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "third-replan", "REPLAN");
        claim = worker.claim();
        captured = worker.capture(claim);
        fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        long third = jdbc.queryForObject(DRAFT_QUERY,
                Long.class, s.plan());
        commands.apply(s.owner(), s.plan(), third, "\"input-2\"", "third-apply");
        assertThat(jdbc.queryForObject(STATE_QUERY, String.class, second))
                .isEqualTo(SUPERSEDED);
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where plan_id=? and state='ACTIVE'",
                Long.class, s.plan())).isEqualTo(1);
        assertThat(jdbc.queryForObject(ACTIVE_QUERY,
                Long.class, s.plan())).isEqualTo(third);
    }

    @Test
    void replacingAlreadyStaleDraftPreservesHistory() {
        var s = setup();
        em.flush();
        long oldRows = jdbc.queryForObject(SESSION_COUNT_QUERY,
                Long.class, s.revision());
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", s.owner());
        em.clear();
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "replace-stale");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject(STATE_QUERY, String.class, s.revision())).isEqualTo(SUPERSEDED);
        assertThat(jdbc.queryForObject(DRAFT_QUERY, Long.class, s.plan())).isNotEqualTo(s.revision());
        assertThat(jdbc.queryForObject(SESSION_COUNT_QUERY,
                Long.class, s.revision())).isEqualTo(oldRows);
    }

    @Test
    void replacementDraftSupersedesPreviousDraft() {
        var s = setup();
        runs.create(s.owner(), LocalDate.of(2026, 12, 14), "generate-again");
        var claim = worker.claim();
        var captured = worker.capture(claim);
        var fallback = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured,
                new PlanningProvider.Result(fallback.allocations(), RULE_BASED));
        em.flush();
        em.clear();
        assertThat(jdbc.queryForObject(STATE_QUERY,
                String.class, s.revision())).isEqualTo(SUPERSEDED);
        assertThat(jdbc.queryForObject(DRAFT_QUERY,
                Long.class, s.plan())).isNotEqualTo(s.revision());
    }

    @Test
    void overflowVersionIsRejectedAsValidationFailure() {
        var s = setup();
        assertThatThrownBy(() -> commands.apply(s.owner(), s.plan(), s.revision(),
                        "\"input-999999999999999999999999\"", "overflow"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Invalid If-Match");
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
                                ACTIVE_QUERY,
                                Long.class,
                                s.plan()))
                .isNull();
        assertThat(
                        jdbc.queryForObject(
                                STATE_QUERY,
                                String.class,
                                s.revision()))
                .isEqualTo("DISCARDED");
    }
}
