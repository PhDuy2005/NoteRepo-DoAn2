package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import com.uit.se.doan2.edumate.W11Oracle.Demand;
import com.uit.se.doan2.edumate.W11Oracle.Input;
import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.service.PlanningCommandService;

@EnabledIfEnvironmentVariable(named = "W11_DIR", matches = ".+")
class W11FinalIntegrationTest extends W11Phase2Harness {
    private static final int NEXT_DEADLINE = W11Oracle.WEEK + 540;

    @Autowired PlanningCommandService commands;

    @Test
    void currentWeekReservesEffortAgainstNextWeekWithoutCredit() throws Exception {
        setup("T09-current-first", 180);
        extendDeadline();
        draft("T09-current-first", generate(GENERATE, "current"), currentInput(180), 180);
        apply();

        long currentRevision = revision;
        selectedWeek = WEEK.plusWeeks(1);
        assertThat(enqueue(GENERATE, "next", 422).path("error").path("code").asString())
                .isEqualTo("NO_ELIGIBLE_TASKS");
        assertThat(active()).isEqualTo(currentRevision);
        assertThat(count("weekly_study_plan")).isOne();
        assertThat(count("planning_run")).isOne();
        assertThat(count(REVISIONS)).isOne();
        assertUncreditedEffort(180);
    }

    @Test
    void applyingOneWeekRejectsCompetingDraftWithoutWritingReceipt() throws Exception {
        setup("T09-competing-weeks", 60);
        extendDeadline();
        selectedWeek = WEEK.plusWeeks(1);
        var nextInput = new Input(480, 0, List.of(), List.of(new Demand(1, 540, 30, 60, 0, 0)), List.of());
        var nextRows = draft("T09-competing-next", generate(GENERATE, "next"), nextInput, 60);
        long nextPlan = plan;
        long nextRevision = revision;

        selectedWeek = WEEK;
        draft("T09-competing-current", generate(GENERATE, "current"), currentInput(60), 60);
        apply();
        long currentRevision = revision;
        String currentVersion = version();
        int receipts = count("command_receipt");

        selectedWeek = WEEK.plusWeeks(1);
        plan = nextPlan;
        var rejected = http(user, command(path(nextRevision) + APPLY, "competing-apply", currentVersion, ""), 409);
        assertThat(rejected.path("error").path("code").asString()).isEqualTo("STALE_PLAN");
        assertThat(active()).isNull();
        assertThat(rows(nextRevision)).isEqualTo(nextRows);
        assertThat(jdbc.queryForObject("select count(*) from weekly_study_plan where owner_id=?"
                + " and active_revision_id=?", Integer.class, user, currentRevision)).isOne();
        assertThat(count(REVISIONS)).isEqualTo(2);
        assertThat(count("command_receipt")).isEqualTo(receipts);
        assertThat(version()).isEqualTo(currentVersion);
        assertUncreditedEffort(60);
    }

    @Test
    void directPlanningCommandsRejectAnotherOwnersDraft() throws Exception {
        setup("T09-direct-owner", 60);
        var original = draft("T09-direct-owner", generate(GENERATE, "owner-draft"), input, 60);
        long other = tx.execute(status -> owner("minh-T09-direct", 480, at(420)));
        long otherVersion = profiles.get(other).inputVersion();
        String otherMatch = "\"input-" + otherVersion + "\"";
        String ownerVersion = version();
        String findReceipts = "select * from command_receipt where owner_id in (?,?) order by id";
        var receipts = jdbc.queryForList(findReceipts, user, other);

        assertThatThrownBy(() -> commands.apply(other, plan, revision, otherMatch, "foreign-apply"))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo("RESOURCE_NOT_FOUND");
        assertThatThrownBy(() -> commands.discard(other, plan, revision, otherMatch))
                .isInstanceOf(AppException.class).extracting("code").isEqualTo("RESOURCE_NOT_FOUND");

        var week = http(user, get("/api/v1/weeks/" + WEEK + "/plan"), 200);
        assertThat(week.path("draftRevisionId").asLong()).isEqualTo(revision);
        assertThat(active()).isNull();
        assertThat(rows(revision)).isEqualTo(original);
        assertThat(version()).isEqualTo(ownerVersion);
        assertThat(profiles.get(other).inputVersion()).isEqualTo(otherVersion);
        assertThat(jdbc.queryForList(findReceipts, user, other)).isEqualTo(receipts);
    }

    private void extendDeadline() {
        tasks.patch(user, task, version(), "extend-deadline", Map.of("deadlineAt", at(NEXT_DEADLINE).toString()));
    }

    private Input currentInput(int effort) {
        return new Input(480, 420, List.of(), List.of(new Demand(1, NEXT_DEADLINE, 30, effort, 0, 0)), List.of());
    }

    private void assertUncreditedEffort(int effort) {
        assertThat(jdbc.queryForObject("select remaining_minutes from academic_task where id=?",
                Integer.class, task)).isEqualTo(effort);
        assertThat(count(LEDGER)).isZero();
    }
}
