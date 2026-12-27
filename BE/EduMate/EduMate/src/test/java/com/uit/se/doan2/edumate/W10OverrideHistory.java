package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot.Allocation;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;
import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;

/** D2.1: follow one busy session and a second, unaudited session across real revisions. */
final class W10OverrideHistory {
    enum FirstCopy { REPLAN, MANUAL, ARCHIVE }

    private record Decision(long logical, long task, LocalDateTime start, LocalDateTime end,
            String source, String facts) {}
    private record Row(long id, Decision decision, boolean pinned, Long raw, Long effective, Long auditId) {}

    private final PlanningWorkerRaceIntegrationTest fixture;
    private final JdbcTemplate jdbc;
    private final long owner;
    private final long plan;
    private final Decision target;
    private final Decision control;
    private final Map<Long, List<Row>> history = new LinkedHashMap<>();
    private final List<Map<String, Object>> audits = new ArrayList<>();
    private Row confirmed;

    W10OverrideHistory(PlanningWorkerRaceIntegrationTest fixture, String source) {
        this.fixture = fixture;
        jdbc = fixture.jdbc;
        owner = fixture.owner();
        // Start between minutes so the first generated slot is editable before confirmation.
        setClock(PlanningWorkerRaceIntegrationTest.NOW.plusSeconds(1));
        plan = fixture.setupActiveForReplan(owner, "AI".equals(source) ? source : "RULE_BASED");
        long initial = active();
        if ("MANUAL".equals(source)) {
            // Simulate a pre-W10 decision only. Both confirmations must still create real audits.
            jdbc.update("update plan_session set source='MANUAL',reason_facts=null,"
                    + "explanation_origin_revision_id=null where revision_id=?", initial);
            jdbc.update("update plan_session set reason_facts=JSON_OBJECT('code','MANUAL_EDIT') "
                    + "where revision_id=? order by start_at limit 1", initial);
        }
        var rows = rows(initial);
        assertThat(rows).hasSize(2);
        target = rows.getFirst().decision();
        control = rows.getLast().decision();
        assertThat(target.start().toInstant(ZoneOffset.UTC)).isAfter(fixture.clock.instant());
        if ("MANUAL".equals(source)) {
            assertThat(control.facts()).isNull();
        }
        assertThat(target.source()).isEqualTo(source);
        assertThat(target.facts()).isNotBlank();
        checkpoint(initial, false);
    }

    void verify(boolean pinned, FirstCopy first) throws Exception {
        var other = first == FirstCopy.ARCHIVE ? addOtherCourse() : null;
        var confirmation = fixture.new F07NormalConfirmation();
        long initial = active();
        confirmation.addBusy(owner, target.start(), target.end());
        long pin = confirmation.confirmEdit(owner, plan, initial, target.logical(), true, "f07-pin");
        recordConfirmation(pin, true);
        if (pinned) {
            // The second slot must still contribute to remaining demand at the protected cutoff.
            setClock(target.start().toInstant(ZoneOffset.UTC).plusSeconds(1));
            assertThat(control.start().toInstant(ZoneOffset.UTC)).isAfter(fixture.clock.instant());
        } else {
            long unpin = confirmation.confirmEdit(owner, plan, pin, target.logical(), false, "f07-unpin");
            recordConfirmation(unpin, false);
            confirmation.checkExplanations(owner, plan, target.logical(), initial, pin, unpin);
        }
        switch (first) {
            case ARCHIVE -> archive(other);
            case MANUAL -> archive(addOtherCourse());
            case REPLAN -> replan(0);
        }
        replan(1);
        replan(2);
        archive(addOtherCourse());
        editAfterArchive();
        assertHistory();
    }

    private void setClock(java.time.Instant instant) {
        when(fixture.clock.instant()).thenReturn(instant);
        when(fixture.clock.withZone(any())).thenReturn(Clock.fixed(instant, ZoneOffset.UTC));
    }

    private long active() {
        return jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?", Long.class, plan);
    }

    private String match() {
        long version = jdbc.queryForObject("select input_version from student_profile where user_id=?",
                Long.class, owner);
        return "\"input-" + version + "\"";
    }

    private void recordConfirmation(long revision, boolean pinned) {
        assertThat(active()).isEqualTo(revision);
        var row = targetRow(rows(revision));
        assertThat(row.pinned()).isEqualTo(pinned);
        assertThat(row.raw()).isNull();
        assertThat(row.effective()).isEqualTo(row.id());
        assertThat(row.auditId()).isPositive();
        var audit = jdbc.queryForMap("select * from manual_override_audit where owner_id=? and allocation_id=?",
                owner, row.id());
        assertThat(audit).containsEntry("id", row.auditId()).containsEntry("action", "SESSION_BUSY_OVERRIDE");
        var detail = fixture.e30Mapper.readTree((String) audit.get("details_json"));
        assertThat(detail.path("revisionId").asLong()).isEqualTo(revision);
        assertThat(detail.path("operation").asString()).isEqualTo("EDIT");
        assertThat(detail.path("confirmationFingerprint").asString()).matches("[0-9a-f]{64}");
        assertThat(detail.path("conflicts").size()).isOne();
        assertThat(detail.path("conflicts").get(0).path("blockId").asLong()).isEqualTo(
                jdbc.queryForObject("select id from busy_block where owner_id=?", Long.class, owner));
        if (!pinned) {
            assertThat(row.id()).isNotEqualTo(confirmed.id());
            assertThat(row.auditId()).isNotEqualTo(confirmed.auditId());
        }
        audits.add(audit);
        confirmed = row;
        checkpoint(revision, false);
    }

    private W10ArchiveContinuityAssertions.AddedCourse addOtherCourse() {
        var added = W10ArchiveContinuityAssertions.addOtherCourse(jdbc, fixture.manualSessions, owner, plan,
                active(), target.start(), history.size());
        assertThat(active()).isEqualTo(added.result().revisionId());
        checkpoint(active(), confirmed != null);
        return added;
    }

    private void archive(W10ArchiveContinuityAssertions.AddedCourse added) {
        long course = added.course();
        long base = active();
        var impact = (CourseService.ArchiveImpact) fixture.courseService.archiveImpact(owner, course).body();
        String input = match();
        var prepared = fixture.archives.prepare(owner, course, input,
                Map.of("confirmationFingerprint", impact.confirmationFingerprint()));
        assertThat(prepared.revisions()).hasSize(1);
        long draft = prepared.revisions().getFirst().revisionId();
        assertThat(active()).isEqualTo(base);
        assertThat(rows(base)).anyMatch(r -> r.decision().task() == added.task());
        assertThat(rows(draft)).noneMatch(r -> r.decision().task() == added.task());
        checkpoint(draft, true);
        var confirmation = new ArchivePreparationService.Confirmation(true,
                impact.confirmationFingerprint(), prepared.revisions());
        fixture.archives.archiveAndApply(owner, course, input, "f07-archive-" + course, confirmation);
        assertThat(active()).isEqualTo(draft);
        checkpoint(draft, true);
    }

    private void editAfterArchive() {
        long base = active();
        long other = rows(base).getLast().decision().logical();
        assertThat(other).isNotIn(target.logical(), control.logical());
        var changed = fixture.manualSessions.edit(owner, plan, base, other, "\"" + base + "\"", "f07-after-archive",
                ManualSessionService.Action.EDIT, new ManualSessionService.Input(null, null, null, true, null, null));
        assertThat(active()).isEqualTo(changed.revisionId()).isNotEqualTo(base);
        assertThat(rows(active())).anyMatch(r -> r.decision().logical() == other && r.pinned());
        checkpoint(active(), true);
    }

    // Round zero offers the unchanged slots of a directly audited base. No draft should be published.
    private void replan(int round) {
        long base = active();
        int demand = 120 + round * 60;
        if (round > 0) {
            jdbc.update("update academic_task set estimated_minutes=?,remaining_minutes=? where id=?",
                    demand, demand, target.task());
            jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        }
        long run = fixture.service.create(owner, PlanningWorkerRaceIntegrationTest.WEEK,
                "f07-replan-" + round, "REPLAN").runId();
        var claim = fixture.worker.claim();
        assertThat(claim.id()).isEqualTo(run);
        var capture = fixture.worker.capture(claim);
        assertThat(capture.inputs().baseActiveRevisionId()).isEqualTo(base);
        var snapshot = capture.inputs().snapshot();
        assertCapture(base, capture);
        var candidate = candidate(capture, round);
        var verified = PlanningEngine.validate(snapshot, candidate);
        assertThat(verified.valid()).as("round %s: %s", round, verified.violations()).isTrue();
        fixture.worker.publish(claim, capture, new PlanningProvider.Result(candidate, "RULE_BASED"));
        var receipt = fixture.service.get(owner, run);
        assertThat(receipt.status()).isEqualTo("SUCCEEDED");
        assertThat(active()).isEqualTo(base);
        Long draft = jdbc.queryForObject("select draft_revision_id from weekly_study_plan where id=?",
                Long.class, plan);
        if (round == 0) {
            assertThat(receipt.replanOutcome()).isEqualTo("NO_CHANGE");
            assertThat(receipt.revisionId()).isNull();
            assertThat(draft).isNull();
            assertThat(jdbc.queryForObject("select count(*) from plan_revision where plan_id=?", Long.class, plan))
                    .isEqualTo((long) history.size());
            checkpoint(base, false);
            return;
        }
        assertThat(draft).isNotNull().isEqualTo(receipt.revisionId());
        assertThat(rows(draft)).hasSize(2 + round);
        checkpoint(draft, true);
        fixture.commands.apply(owner, plan, draft, match(), "f07-apply-" + round);
        assertThat(active()).isEqualTo(draft);
        checkpoint(draft, true);
    }

    private List<Allocation> candidate(PlanningWorkerTransactions.Captured capture, int round) {
        if (confirmed.pinned() && round > 0) {
            var generated = PlanningEngine.generate(capture.inputs().snapshot());
            assertThat(generated.valid()).isTrue();
            return generated.allocations();
        }
        // The provider fixture returns the exact busy slot, which fallback would avoid.
        var candidate = new ArrayList<Allocation>();
        for (var row : capture.baseRows()) {
            candidate.add(new Allocation(row.getLogicalSessionId(), row.getTaskId(),
                    LocalDateTime.ofInstant(row.getStartAt(), ZoneOffset.UTC),
                    LocalDateTime.ofInstant(row.getEndAt(), ZoneOffset.UTC), row.isPinned(), false));
        }
        if (round > 0) {
            candidate.add(new Allocation(19000 + round, target.task(), target.start().plusDays(round),
                    target.end().plusDays(round), false, false));
        }
        return candidate;
    }

    private void assertCapture(long base, PlanningWorkerTransactions.Captured capture) {
        var snapshot = capture.inputs().snapshot();
        var saved = targetRow(history.get(base));
        assertThat(capture.baseRows()).filteredOn(a -> a.getLogicalSessionId() == target.logical())
                .singleElement().satisfies(a -> {
                    assertThat(a.getId()).isEqualTo(saved.id());
                    assertThat(a.getOverrideOriginAllocationId()).isEqualTo(saved.raw());
                    assertThat(a.getSource()).isEqualTo(target.source());
                    assertThat(a.getReasonFacts()).isEqualTo(target.facts());
                });
        var slot = new Allocation(target.logical(), target.task(), target.start(), target.end(),
                confirmed.pinned(), false);
        if (confirmed.pinned()) {
            assertThat(snapshot.protectedAllocations()).contains(slot);
            assertThat(snapshot.preservedOverrideOrigins()).containsEntry(target.logical(), confirmed.id());
        } else {
            assertThat(snapshot.exactBusyOverrides()).containsExactly(slot);
            assertThat(snapshot.protectedAllocations()).extracting(Allocation::id).doesNotContain(target.logical());
        }
        checkpoint(base, saved.raw() != null);
    }

    private List<Row> rows(long revision) {
        // A raw null is effective only when the allocation itself has a direct audit.
        return jdbc.query("""
                select p.id,p.logical_session_id,p.task_id,p.start_at,p.end_at,p.source,p.reason_facts,
                       p.pinned,p.override_origin_allocation_id,a.allocation_id,a.id
                from plan_session p left join manual_override_audit a on a.owner_id=p.owner_id
                    and a.allocation_id=coalesce(p.override_origin_allocation_id,p.id)
                    and a.action='SESSION_BUSY_OVERRIDE'
                where p.owner_id=? and p.plan_id=? and p.revision_id=? order by p.start_at,p.id
                """, (rs, index) -> new Row(rs.getLong(1), new Decision(rs.getLong(2), rs.getLong(3),
                rs.getObject(4, LocalDateTime.class), rs.getObject(5, LocalDateTime.class),
                rs.getString(6), rs.getString(7)), rs.getBoolean(8), rs.getObject(9, Long.class),
                rs.getObject(10, Long.class), rs.getObject(11, Long.class)), owner, plan, revision);
    }

    private Row targetRow(List<Row> rows) {
        return rows.stream().filter(r -> r.decision().logical() == target.logical()).findFirst().orElseThrow();
    }

    private void checkpoint(long revision, boolean copy) {
        var current = rows(revision);
        var row = targetRow(current);
        assertThat(row.decision()).isEqualTo(target);
        assertThat(row.pinned()).isEqualTo(confirmed != null && confirmed.pinned());
        assertThat(row.raw()).isEqualTo(copy ? confirmed.id() : null);
        assertThat(row.effective()).isEqualTo(confirmed == null ? null : confirmed.id());
        assertThat(row.auditId()).isEqualTo(confirmed == null ? null : confirmed.auditId());
        assertThat(current).extracting(Row::decision).containsOnlyOnce(control, target);
        assertThat(current).filteredOn(r -> r.decision().logical() != target.logical()).allSatisfy(r -> {
            assertThat(r.raw()).isNull();
            assertThat(r.effective()).isNull();
            assertThat(r.auditId()).isNull();
        });
        var previous = history.putIfAbsent(revision, current);
        if (previous != null) {
            assertThat(current).isEqualTo(previous);
        }
        assertThat(jdbc.queryForList("select * from manual_override_audit where owner_id=? order by id", owner))
                .hasSize(audits.size()).containsExactlyElementsOf(audits);
    }

    private void assertHistory() {
        var first = explanation(history.keySet().iterator().next());
        assertThat(first.status()).isEqualTo("MANUAL".equals(target.source()) ? "INSUFFICIENT_EVIDENCE" : "GROUNDED");
        history.forEach((revision, saved) -> {
            assertThat(rows(revision)).isEqualTo(saved);
            var copy = explanation(revision);
            assertThat(copy.status()).isEqualTo(first.status());
            assertThat(copy.text()).isEqualTo(first.text());
            assertThat(copy.factors()).isEqualTo(first.factors());
        });
    }

    private PlanningQueryService.Explanation explanation(long revision) {
        return (PlanningQueryService.Explanation) fixture.queries.explanation(owner, plan, revision, target.logical())
                .body();
    }
}
