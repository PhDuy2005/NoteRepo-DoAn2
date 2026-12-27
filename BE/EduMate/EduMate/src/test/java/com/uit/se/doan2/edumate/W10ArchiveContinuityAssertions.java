package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;

import com.uit.se.doan2.edumate.course.service.CourseService;
import com.uit.se.doan2.edumate.planning.service.ArchivePreparationService;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;

final class W10ArchiveContinuityAssertions {
    private W10ArchiveContinuityAssertions() { }

    static void verify(JdbcTemplate jdbc, ManualSessionService manual, ArchivePreparationService archive,
            CourseService courses, PlanningQueryService queries, long owner, long plan, long origin,
            long logical, LocalDateTime start, Map<String, Object> original, List<Long> history) {
        var added = addOtherCourse(jdbc, manual, owner, plan, history.getLast(), start, history.size());
        long course = added.course();
        long task = added.task();
        var add = added.result();
        history.add(add.revisionId());
        var impact = (CourseService.ArchiveImpact) courses.archiveImpact(owner, course).body();
        String match = "\"input-" + add.inputVersion() + "\"";
        var prepared = archive.prepare(owner, course, match, Map.of("confirmationFingerprint",
                impact.confirmationFingerprint()));
        assertThat(prepared.revisions()).hasSize(1);
        long draft = prepared.revisions().getFirst().revisionId();
        assertThat(jdbc.queryForObject("select count(*) from plan_session where revision_id=? and task_id=?",
                Long.class, draft, task)).isZero();
        var confirmation = new ArchivePreparationService.Confirmation(true,
                impact.confirmationFingerprint(), prepared.revisions());
        String key = "e30-chain-archive-" + course;
        var receipt = archive.archiveAndApply(owner, course, match, key, confirmation);
        assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                Long.class, plan)).isEqualTo(draft);
        long revisions = jdbc.queryForObject("select count(*) from plan_revision where owner_id=?", Long.class, owner);
        assertThat(archive.archiveAndApply(owner, course, match, key, confirmation))
                .isEqualTo(receipt);
        assertThat(jdbc.queryForObject("select count(*) from plan_revision where owner_id=?", Long.class, owner))
                .isEqualTo(revisions);
        history.add(draft);
        assertHistory(jdbc, queries, owner, plan, origin, logical, original, history);
    }

    record AddedCourse(long course, long task, ManualSessionService.Result result) {}

    static AddedCourse addOtherCourse(JdbcTemplate jdbc, ManualSessionService manual, long owner, long plan,
            long active, LocalDateTime start, int historySize) {
        jdbc.update("insert into course(owner_id,name,color) values(?,?,'#4765BC')",
                owner, "Simulated archive course " + historySize);
        long course = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("insert into academic_task(owner_id,course_id,title,type,deadline_at,"
                + "estimated_minutes,remaining_minutes,importance_tenths) values(?,?,?,'OTHER',?,60,60,30)",
                owner, course, "Simulated archive task", Timestamp.from(PlanningWorkerRaceIntegrationTest.NOW
                        .plusSeconds(86400L * 10)));
        long task = jdbc.queryForObject("select last_insert_id()", Long.class);
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        var addStart = start.plusDays(3).toInstant(ZoneOffset.UTC);
        var add = manual.edit(owner, plan, active, null, "\"" + active + "\"", "e30-chain-add-" + course,
                ManualSessionService.Action.ADD, new ManualSessionService.Input(task, addStart,
                        addStart.plusSeconds(3600), false, null, null));
        return new AddedCourse(course, task, add);
    }

    private static void assertHistory(JdbcTemplate jdbc, PlanningQueryService queries, long owner, long plan,
            long origin, long logical, Map<String, Object> original, List<Long> history) {
        var first = (PlanningQueryService.Explanation) queries.explanation(owner, plan, history.getFirst(), logical)
                .body();
        assertThat(first.status()).isEqualTo("GROUNDED");
        assertThat(first.text()).isNotBlank();
        for (long revision : history) {
            var copied = jdbc.queryForMap("select id,source,reason_facts,override_origin_allocation_id "
                    + "from plan_session where revision_id=? and logical_session_id=?", revision, logical);
            assertThat(copied.get("source")).isEqualTo(original.get("source"));
            assertThat(copied.get("reason_facts")).isEqualTo(original.get("reason_facts"));
            long effective = copied.get("override_origin_allocation_id") == null
                    ? ((Number) copied.get("id")).longValue()
                    : ((Number) copied.get("override_origin_allocation_id")).longValue();
            assertThat(effective).isEqualTo(origin);
            if (revision != history.getFirst()) {
                assertThat(((Number) copied.get("override_origin_allocation_id")).longValue()).isEqualTo(origin);
            }
            var explanation = (PlanningQueryService.Explanation) queries.explanation(owner, plan, revision, logical)
                    .body();
            assertThat(explanation.status()).isEqualTo(first.status());
            assertThat(explanation.text()).isEqualTo(first.text());
            assertThat(explanation.factors()).isEqualTo(first.factors());
        }
        assertThat(jdbc.queryForObject("select count(*) from manual_override_audit where owner_id=?",
                Long.class, owner)).isEqualTo(1L);
    }
}
