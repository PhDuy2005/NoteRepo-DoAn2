package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.uit.se.doan2.edumate.availability.service.AvailabilityService;
import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;

class ReplanRecommendationIntegrationTest extends PlanningCommandIntegrationTest {
    @Autowired AvailabilityService availability;

    @Test
    void createdOneOffSurvivesReplayAndAppearsInWeekRecommendation() {
        var fixture = setup();
        commands.apply(fixture.owner(), fixture.plan(), fixture.revision(), "\"input-0\"", "initial-apply");
        var input = Map.<String, Object>of("title", "Exam", "kind", "ONE_OFF",
                "localDate", "2026-12-17", "startMinute", 720, "endMinute", 780);
        var first = availability.mutate(fixture.owner(), "POST", null, null, "one-off", input);
        var replay = availability.mutate(fixture.owner(), "POST", null, null, "one-off", input);
        assertThat(replay.version()).isEqualTo(first.version());
        em.flush();
        em.clear();
        var week = (PlanningQueryService.Week) queries.week(fixture.owner(), LocalDate.of(2026, 12, 14)).body();
        assertThat(week.replan().eligible()).isTrue();
        assertThat(week.replan().hasNewOneOff()).isTrue();
        assertThat(week.replan().recommended()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from busy_block where owner_id=? "
                + "and replan_one_off_create_version=?", Integer.class, fixture.owner(), first.version())).isEqualTo(1);
    }
}
