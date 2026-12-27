package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService;

/** Tamper with committed rows outside the command transaction, then read back durable state. */
final class W10OverrideRejection {
    enum CopyFault { CLEARED, SAME_TUPLE, EXTRA_AUDIT, SELF, INTERMEDIATE, READ_FAILURE }
    enum Fault { NEW_RAW, NEW_DIRECT, NEW_INVALID_AUDIT, NEW_SELF }

    private static final String KEY = "f07-reject";
    private static final String STALE = "STALE_PLAN";
    private static final String READ_ERROR = "simulated audit read failure";
    private final ReplanApplyIntegrationTest app;
    private final JdbcTemplate jdbc;
    private final long owner;
    private final long plan;
    private final long initial;
    private final long first;
    private final long task;
    private final LocalDateTime start;
    private final boolean liveBusy;

    W10OverrideRejection(ReplanApplyIntegrationTest app) {
        this(app, false);
    }

    W10OverrideRejection(ReplanApplyIntegrationTest app, boolean liveBusy) {
        this.app = app;
        this.liveBusy = liveBusy;
        jdbc = app.jdbc;
        owner = app.owner();
        when(app.clock.instant()).thenReturn(PlanningWorkerRaceIntegrationTest.NOW.plusSeconds(1));
        plan = app.setupActiveForReplan(owner);
        initial = active();
        first = target(initial);
        task = jdbc.queryForObject("select task_id from plan_session where id=?", Long.class, first);
        start = jdbc.queryForObject("select start_at from plan_session where id=?", LocalDateTime.class, first);
        if (!liveBusy) {
            // Simulated historical confirmation. The live one-off is unrelated and must remain unacknowledged.
            audit(first, true);
            app.new F07NormalConfirmation().addBusy(owner, start.plusDays(4), start.plusDays(4).plusMinutes(30));
        }
    }

    void replaceExactIdentity() throws Exception {
        long draft = exactDraft();
        long copy = target(draft);
        assertThat(jdbc.update("insert into study_session(owner_id,plan_id,created_at) values(?,?,?)",
                owner, plan, java.sql.Timestamp.from(PlanningWorkerRaceIntegrationTest.NOW))).isOne();
        long replacement = jdbc.queryForObject("select max(id) from study_session where owner_id=?", Long.class, owner);
        assertThat(replacement).isNotEqualTo(logical(copy));
        assertThat(jdbc.update("update plan_session set logical_session_id=?,override_origin_allocation_id=null "
                + "where id=?", replacement, copy)).isOne();
        conflict(rejected(() -> applyDraft(draft)), STALE);
    }

    void applyExactIdentity() throws Exception {
        long draft = exactDraft();
        applyDraft(draft);
        assertThat(active()).isEqualTo(draft);
    }

    private long exactDraft() throws Exception {
        long logical = logical(first);
        var end = jdbc.queryForObject("select end_at from plan_session where id=?", LocalDateTime.class, first);
        if (liveBusy) {
            var confirmation = app.new F07NormalConfirmation();
            confirmation.addBusy(owner, start, end);
            long pin = confirmation.confirmEdit(owner, plan, initial, logical, true, "pin");
            confirmation.confirmEdit(owner, plan, pin, logical, false, "unpin");
        }
        var snapshot = app.snapshots.assemble(owner, PlanningWorkerRaceIntegrationTest.WEEK).snapshot();
        assertThat(snapshot.unavailable().stream().anyMatch(i -> i.start().isBefore(end) && i.end().isAfter(start)))
                .isEqualTo(liveBusy);
        assertThat(snapshot.exactBusyOverrides()).extracting(Allocation::id).containsExactly(logical);
        long base = target(active());
        long draft = changedDraft();
        long copy = target(draft);
        assertThat(logical(copy)).isEqualTo(logical);
        assertThat(origin(copy)).isEqualTo(base);
        return draft;
    }

    private long logical(long id) {
        return jdbc.queryForObject("select logical_session_id from plan_session where id=?", Long.class, id);
    }

    void apply(Fault fault) {
        addCourse(0);
        long draft = changedDraft();
        long added = newRow(draft);
        switch (fault) {
            case NEW_RAW -> raw(added, historicalTwin(added));
            case NEW_DIRECT -> audit(added, true);
            case NEW_INVALID_AUDIT -> audit(added, false);
            case NEW_SELF -> raw(added, added);
        }
        var failure = rejected(() -> applyDraft(draft));
        if (failure instanceof IllegalStateException && fault == Fault.NEW_INVALID_AUDIT) {
            invalid(failure, "Invalid override audit");
        } else if (failure instanceof IllegalStateException && fault == Fault.NEW_SELF) {
            invalid(failure, "Missing override origin audit");
        } else {
            conflict(failure, STALE);
        }
    }

    void applyCopy(CopyFault fault) {
        prepareBase(fault);
        long base = target(active());
        long draft = changedDraft();
        long copy = target(draft);
        assertThat(origin(copy)).isEqualTo(origin(base));
        corrupt(fault, copy, base);
        checkFailure(rejected(() -> applyDraft(draft)), fault, STALE);
    }

    void archive(CopyFault fault) {
        long course = prepareBase(fault);
        long base = target(active());
        var impact = (CourseService.ArchiveImpact) app.courseService.archiveImpact(owner, course).body();
        String match = match();
        var prepared = app.archives.prepare(owner, course, match,
                Map.of("confirmationFingerprint", impact.confirmationFingerprint()));
        var confirmation = new ArchivePreparationService.Confirmation(true,
                impact.confirmationFingerprint(), prepared.revisions());
        long copy = target(prepared.revisions().getFirst().revisionId());
        assertThat(origin(copy)).isEqualTo(origin(base));
        corrupt(fault, copy, base);
        var failure = rejected(() -> app.archives.archiveAndApply(owner, course, match, KEY, confirmation));
        switch (fault) {
            case SELF, INTERMEDIATE -> invalid(failure, "Missing override origin audit");
            default -> checkFailure(failure, fault, "ARCHIVE_IMPACT_STALE");
        }
    }

    void publish(CopyFault fault) {
        prepareBase(fault);
        long intermediate = target(active());
        if (fault == CopyFault.INTERMEDIATE) {
            addCourse(1);
        }
        long base = target(active());
        Runnable publish = publication(true);
        corrupt(fault, base, intermediate);
        var failure = rejected(publish);
        switch (fault) {
            case SELF, INTERMEDIATE -> invalid(failure, "Missing override origin audit");
            case CLEARED, SAME_TUPLE -> invalid(failure, "Replan base changed");
            default -> checkFailure(failure, fault, STALE);
        }
    }

    void noChange() {
        assertThat(origin(first)).isNull();
        var publish = publication(false);
        var before = state();
        publish.run();
        var run = jdbc.queryForMap("select status,replan_outcome,revision_id from planning_run "
                + "where owner_id=? and mode='REPLAN'", owner);
        assertThat(run).containsEntry("status", "SUCCEEDED").containsEntry("replan_outcome", "NO_CHANGE")
                .containsEntry("revision_id", null);
        assertThat(state()).isEqualTo(before);

        // Publish a real changed draft, then remove only the extra slot to reach Apply's no-op guard.
        long draft = changedDraft();
        assertThat(origin(target(draft))).isEqualTo(first);
        assertThat(jdbc.update("delete from plan_session where id=?", newRow(draft))).isOne();
        conflict(rejected(() -> applyDraft(draft)), "NO_CHANGE");
    }

    private long prepareBase(CopyFault fault) {
        long course = addCourse(0);
        if (fault == CopyFault.SAME_TUPLE) {
            // Two distinct direct confirmations of the very same logical session and instants.
            long other = target(active());
            raw(other, null);
            audit(other, true);
            course = addCourse(1);
            assertThat(origin(target(active()))).isEqualTo(other).isNotEqualTo(first);
        }
        return course;
    }

    private long addCourse(int offset) {
        return W10ArchiveContinuityAssertions.addOtherCourse(jdbc, app.manualSessions, owner, plan,
                active(), start.minusDays(offset), offset).course();
    }

    private void corrupt(CopyFault fault, long id, long intermediate) {
        assertThat(origin(id)).isNotNull();
        switch (fault) {
            case CLEARED -> raw(id, null);
            case SAME_TUPLE -> raw(id, first);
            case EXTRA_AUDIT -> audit(id, true);
            case SELF -> raw(id, id);
            case INTERMEDIATE -> {
                assertThat(intermediate).isNotEqualTo(id);
                assertThat(origin(intermediate)).isEqualTo(first);
                raw(id, intermediate);
            }
            case READ_FAILURE -> doThrow(new DataAccessResourceFailureException(READ_ERROR))
                    .when(app.auditReads).findByOwnerIdAndAllocationId(owner, id);
        }
    }

    private static void checkFailure(Throwable failure, CopyFault fault, String stale) {
        switch (fault) {
            case READ_FAILURE -> assertThat(failure).isInstanceOf(DataAccessResourceFailureException.class)
                    .hasMessage(READ_ERROR);
            case EXTRA_AUDIT -> invalid(failure, "Copy has direct audit");
            default -> conflict(failure, stale);
        }
    }

    private static void invalid(Throwable failure, String reason) {
        assertThat(failure).isInstanceOf(IllegalStateException.class).hasMessage(reason);
    }

    private static void conflict(Throwable failure, String code) {
        assertThat(failure).isInstanceOfSatisfying(AppException.class,
                error -> {
                    assertThat(error.getStatus().value()).isEqualTo(409);
                    assertThat(error.getCode()).isEqualTo(code);
                });
    }

    private long changedDraft() {
        publication(true).run();
        long draft = jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                Long.class, plan);
        assertThat(jdbc.queryForObject("select count(*) from planning_run_replan_signal s "
                + "join planning_run r on r.id=s.run_id where r.revision_id=?", Long.class, draft)).isOne();
        return draft;
    }

    private Runnable publication(boolean change) {
        if (change) {
            jdbc.update("update academic_task set estimated_minutes=180,remaining_minutes=180 where id=?", task);
            jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        }
        long run = app.service.create(owner, PlanningWorkerRaceIntegrationTest.WEEK,
                "f07-publish-" + change, "REPLAN").runId();
        var claim = app.worker.claim();
        assertThat(claim.id()).isEqualTo(run);
        var capture = app.worker.capture(claim);
        assertThat(capture.signals()).hasSize(1);
        var slots = new ArrayList<Allocation>();
        for (var row : capture.baseRows()) {
            // Editable provider IDs have no authority, even on a semantic no-op.
            slots.add(new Allocation(90000 + slots.size(), row.getTaskId(),
                    LocalDateTime.ofInstant(row.getStartAt(), ZoneOffset.UTC),
                    LocalDateTime.ofInstant(row.getEndAt(), ZoneOffset.UTC), false, false));
        }
        if (change) {
            slots.add(new Allocation(91000, task, start.plusDays(1), start.plusDays(1).plusHours(1), false, false));
        }
        var validation = PlanningEngine.validate(capture.inputs().snapshot(), slots);
        assertThat(validation.valid()).as("%s", validation.violations()).isTrue();
        var result = new PlanningProvider.Result(slots, PlanningWorkerRaceIntegrationTest.RULE_BASED);
        return () -> app.worker.publish(claim, capture, result);
    }

    private long active() {
        return jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?", Long.class, plan);
    }

    private long target(long revision) {
        return jdbc.queryForObject("select id from plan_session where revision_id=? order by start_at limit 1",
                Long.class, revision);
    }

    private long newRow(long draft) {
        return jdbc.queryForObject("""
                select d.id from plan_session d where d.revision_id=? and not exists (
                    select 1 from plan_session b where b.revision_id=? and b.logical_session_id=d.logical_session_id)
                """, Long.class, draft, active());
    }

    private Long origin(long id) {
        return jdbc.queryForObject("select override_origin_allocation_id from plan_session where id=?",
                Long.class, id);
    }

    private void raw(long id, Long origin) {
        assertThat(jdbc.update("update plan_session set override_origin_allocation_id=? where id=?",
                origin, id)).isOne();
    }

    private long historicalTwin(long added) {
        // Same tuple and logical ID in a superseded revision, absent from the actual base.
        assertThat(jdbc.update("""
                insert into plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,
                    end_at,pinned,source,created_at)
                select owner_id,plan_id,?,logical_session_id,task_id,start_at,end_at,pinned,source,created_at
                from plan_session where id=?
                """, initial, added)).isOne();
        long twin = jdbc.queryForObject("select id from plan_session where revision_id=? and "
                + "logical_session_id=(select logical_session_id from plan_session where id=?)",
                Long.class, initial, added);
        audit(twin, true);
        return twin;
    }

    private void audit(long id, boolean valid) {
        assertThat(jdbc.update("""
                insert into manual_override_audit(owner_id,actor_id,allocation_id,action,details_json,created_at)
                select owner_id,owner_id,id,'SESSION_BUSY_OVERRIDE',
                    json_object('operation','EDIT','revisionId',revision_id,'confirmationFingerprint',?,
                        'conflicts',json_array(json_object('blockId',42,
                            'startAt',date_format(start_at,'%Y-%m-%dT%H:%i:%sZ'),
                            'endAt',date_format(end_at,'%Y-%m-%dT%H:%i:%sZ')))),created_at
                from plan_session where id=?
                """, valid ? "a".repeat(64) : "bad", id)).isOne();
    }

    private String match() {
        return "\"input-" + jdbc.queryForObject("select input_version from student_profile where user_id=?",
                Long.class, owner) + "\"";
    }

    private void applyDraft(long draft) {
        app.commands.apply(owner, plan, draft, match(), KEY);
    }

    private Throwable rejected(Runnable command) {
        var before = state();
        var runs = rows("select * from planning_run where owner_id=? order by id");
        var failure = catchThrowable(command::run);
        assertThat(failure).as("owner %s must reject the corrupted draft or base", owner).isNotNull();
        assertThat(state()).isEqualTo(before);
        assertThat(rows("select * from planning_run where owner_id=? order by id")).isEqualTo(runs);
        return failure;
    }

    private List<Map<String, Object>> rows(String sql) {
        return jdbc.queryForList(sql, owner);
    }

    private Map<String, ?> state() {
        return Map.ofEntries(
                Map.entry("plan", rows("select * from weekly_study_plan where owner_id=?")),
                Map.entry("revision", rows("select * from plan_revision where owner_id=? order by id")),
                Map.entry("logical", rows("select * from study_session where owner_id=? order by id")),
                Map.entry("allocation", rows("select * from plan_session where owner_id=? order by id")),
                Map.entry("audit", rows("select * from manual_override_audit where owner_id=? order by id")),
                Map.entry("receipt", rows("select * from command_receipt where owner_id=? order by id")),
                Map.entry("watermark", rows("select * from weekly_replan_signal_ack where owner_id=? "
                        + "order by week_start,signal_kind,source_id")),
                Map.entry("signals", rows("select s.* from planning_run_replan_signal s join planning_run r "
                        + "on s.run_id=r.id where r.owner_id=? order by run_id,signal_kind,source_id")),
                Map.entry("version", rows("select input_version from student_profile where user_id=?")),
                Map.entry("course", rows("select * from course where owner_id=? order by id")),
                Map.entry("task", rows("select * from academic_task where owner_id=? order by id")));
    }
}
