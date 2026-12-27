package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import com.uit.se.doan2.edumate.security.CurrentUser;

@AutoConfigureMockMvc
class ReplanRunApiIntegrationTest extends PlanningWorkerRaceIntegrationTest {
    private static final String INITIAL = "initial";
    private static final String ERROR_CODE = "$.error.code";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    private static final String PATH = "/api/v1/planning-runs";
    private static final String BODY = "{\"weekStart\":\"2026-12-14\",\"mode\":\"REPLAN\"}";
    @Autowired MockMvc mvc;

    private RequestPostProcessor user(long owner) {
        return authentication(new UsernamePasswordAuthenticationToken(new CurrentUser(owner, "simulated", 0), null,
                java.util.List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    @Test
    void replayModeEligibilityLaneAndTerminalSseUseOwnerScopedDurableState() throws Exception {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        long initial = jdbc.queryForObject("select id from planning_run where owner_id=? and idempotency_key='initial'",
                Long.class, owner);
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, INITIAL)
                .contentType(MediaType.APPLICATION_JSON).content("{\"weekStart\":\"2026-12-14\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.runId").value(initial))
                .andExpect(jsonPath("$.data.mode").value("GENERATE"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, INITIAL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-14\",\"mode\":\"GENERATE\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.runId").value(initial));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, INITIAL)
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath(ERROR_CODE).value("IDEMPOTENCY_CONFLICT"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, INITIAL)
                .contentType(MediaType.APPLICATION_JSON).content("{\"weekStart\":\"2026-12-21\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("IDEMPOTENCY_CONFLICT"));
        long anotherOwner = owner();
        mvc.perform(post(PATH).with(user(anotherOwner)).header(IDEMPOTENCY_KEY, INITIAL)
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath(ERROR_CODE).value("ACTIVE_PLAN_REQUIRED"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "new-generate")
                .contentType(MediaType.APPLICATION_JSON).content("{\"weekStart\":\"2026-12-14\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("REPLAN_REQUIRED"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "bad-mode")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-14\",\"mode\":null}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "unknown-mode")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-14\",\"mode\":\"INVALID\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "previous")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-07\",\"mode\":\"REPLAN\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("REPLAN_WINDOW_CLOSED"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "api-replan")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isAccepted());
        long run = jdbc.queryForObject("select id from planning_run where owner_id=? and idempotency_key='api-replan'",
                Long.class, owner);
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "another")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath(ERROR_CODE).value("RUN_IN_PROGRESS"));
        var claim = worker.claim();
        assertThat(claim.id()).isEqualTo(run);
        var captured = worker.capture(claim);
        var candidate = PlanningEngine.generate(captured.inputs().snapshot());
        worker.publish(claim, captured, new PlanningProvider.Result(candidate.allocations(), "RULE_BASED"));
        mvc.perform(get(PATH + "/{id}", run).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mode").value("REPLAN"))
                .andExpect(jsonPath("$.data.replanOutcome").value("NO_CHANGE"));
        long other = owner();
        mvc.perform(get(PATH + "/{id}", run).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(PATH + "/{id}/events", run).with(user(other))).andExpect(status().isNotFound());
        var stream = mvc.perform(get(PATH + "/{id}/events", run).with(user(owner))).andReturn();
        var body = mvc.perform(asyncDispatch(stream)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        assertThat(body).contains("\"mode\":\"REPLAN\"", "\"replanOutcome\":\"NO_CHANGE\"");
        assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                Long.class, plan)).isNotNull();
    }

    @Test
    void generateRejectsFullyReservedDemandWithoutConsumingKey() throws Exception {
        long owner = owner();
        setupActiveForReplan(owner);
        String nextWeek = "{\"weekStart\":\"2026-12-21\"}";
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "next")
                .contentType(MediaType.APPLICATION_JSON).content(nextWeek))
                .andExpect(status().is(422)).andExpect(jsonPath(ERROR_CODE).value("NO_ELIGIBLE_TASKS"));
        assertThat(jdbc.queryForObject("select count(*) from planning_run where owner_id=? and week_start=?",
                Long.class, owner, WEEK.plusWeeks(1))).isZero();

        jdbc.update("update academic_task set remaining_minutes=180,estimated_minutes=180 where owner_id=?", owner);
        jdbc.update("update student_profile set input_version=input_version+1 where user_id=?", owner);
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "next")
                .contentType(MediaType.APPLICATION_JSON).content(nextWeek))
                .andExpect(status().isAccepted());
    }

    @Test
    void replanRequiresActiveAndCurrentWeek() throws Exception {
        long owner = owner();
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "no-active")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath(ERROR_CODE).value("ACTIVE_PLAN_REQUIRED"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "future")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-21\",\"mode\":\"REPLAN\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("REPLAN_WINDOW_CLOSED"));
        mvc.perform(post(PATH).with(user(owner)).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void activeNextWeekBlocksBothModesAndPersistedGenerateKeyReplays() throws Exception {
        long owner = owner();
        long plan = setupActiveForReplan(owner);
        jdbc.update("update weekly_study_plan set week_start=? where id=?", java.sql.Date.valueOf(WEEK.plusWeeks(1)),
                plan);
        long revision = jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=?",
                Long.class, plan);
        jdbc.update("insert into planning_run(owner_id,week_start,idempotency_key,status,revision_id,deadline_at,"
                        + "created_at,updated_at) values(?,?,?,'SUCCEEDED',?,?,?,?)", owner,
                java.sql.Date.valueOf(WEEK.plusWeeks(1)), "legacy-generate", revision,
                java.sql.Timestamp.from(NOW.plusSeconds(60)), java.sql.Timestamp.from(NOW),
                java.sql.Timestamp.from(NOW));
        long legacy = jdbc.queryForObject("select id from planning_run where owner_id=? and idempotency_key=?",
                Long.class, owner, "legacy-generate");
        String week = "{\"weekStart\":\"2026-12-21\"}";
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "legacy-generate")
                .contentType(MediaType.APPLICATION_JSON).content(week))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.runId").value(legacy))
                .andExpect(jsonPath("$.data.mode").value("GENERATE"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "new-next-generate")
                .contentType(MediaType.APPLICATION_JSON).content(week))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("REPLAN_REQUIRED"));
        mvc.perform(post(PATH).with(user(owner)).header(IDEMPOTENCY_KEY, "new-next-replan")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekStart\":\"2026-12-21\",\"mode\":\"REPLAN\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath(ERROR_CODE).value("REPLAN_WINDOW_CLOSED"));
    }
}
