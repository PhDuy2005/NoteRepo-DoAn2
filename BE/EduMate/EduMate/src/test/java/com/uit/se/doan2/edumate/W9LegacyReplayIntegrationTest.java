package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.Base64;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.service.PlanningRunService;

@SpringBootTest(properties = "edumate.planning.worker-enabled=false")
@ActiveProfiles("test")
@ContextConfiguration(initializers = W9LegacyReplayIntegrationTest.LegacyInitializer.class)
@EnabledIfEnvironmentVariable(named = "W9_LEGACY_REPLAY", matches = "true")
class W9LegacyReplayIntegrationTest {
    private static final String GENERATE = "GENERATE";
    private static final String URL = "jdbc:mysql://127.0.0.1:13337/app_test";
    @Autowired PlanningRunService runs;
    @Autowired JdbcTemplate jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "legacy_replay_admin_disabled");
        registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> "legacy-replay-password-123");
    }

    static final class LegacyInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            if (!URL.equals(System.getenv("DB_URL"))) {
                throw new IllegalStateException("Refusing non-isolated legacy replay datasource");
            }
            new CourseTestDatasourceInitializer().initialize(context);
            var env = context.getEnvironment();
            String user = env.getProperty("spring.datasource.username");
            String password = env.getProperty("spring.datasource.password");
            try (var connection = DriverManager.getConnection(URL, user, password);
                    var tables = connection.getMetaData().getTables(connection.getCatalog(), null, "%", null)) {
                if (tables.next()) {
                    throw new IllegalStateException("Legacy replay schema must start empty");
                }
            } catch (java.sql.SQLException failure) {
                throw new IllegalStateException(failure);
            }
            Flyway.configure().dataSource(URL, user, password).target("14").load().migrate();
            seed(user, password);
        }

        private void seed(String user, String password) {
            try (var connection = DriverManager.getConnection(URL, user, password);
                    var sql = connection.createStatement()) {
                sql.executeUpdate("insert into app_user(id,username,password_hash,created_at,updated_at) "
                        + "values(801,'legacy-replay','fictional',now(6),now(6))");
                sql.executeUpdate("insert into student_profile(user_id,full_name,zone_id,target_session_minutes,"
                        + "max_daily_minutes,preferred_period,input_version,created_at,updated_at) "
                        + "values(801,'Simulated Student','UTC',60,240,'ANY',1,now(6),now(6))");
                sql.executeUpdate("insert into weekly_study_plan(id,owner_id,week_start,created_at,updated_at) "
                        + "values(801,801,'2026-12-21',now(6),now(6))");
                sql.executeUpdate("insert into plan_revision(id,owner_id,plan_id,revision_no,state,source,"
                        + "input_version,cutoff_at,created_at,applied_at,rules_version,zone_id) "
                        + "values(801,801,801,1,'ACTIVE','GENERATE',0,now(6),now(6),now(6),'v1','UTC')");
                sql.executeUpdate("update weekly_study_plan set active_revision_id=801 where id=801");
                sql.executeUpdate("insert into planning_run(id,owner_id,week_start,idempotency_key,status,revision_id,"
                        + "deadline_at,created_at,updated_at) values(803,801,'2026-12-21','legacy','SUCCEEDED',"
                        + "801,now(6),now(6),now(6))");
                sql.executeUpdate("insert into planning_run(id,owner_id,week_start,idempotency_key,status,claim_token,"
                        + "lease_until,deadline_at,created_at,updated_at) values "
                        + "(804,801,'2026-12-21','first','RUNNING','first-token',now(6)+interval 1 minute,"
                        + "now(6)+interval 1 hour,now(6)-interval 5 minute,now(6)),"
                        + "(805,801,'2026-12-21','second','RUNNING','second-token',now(6)+interval 1 minute,"
                        + "now(6)+interval 1 hour,now(6)-interval 4 minute,now(6)),"
                        + "(806,801,'2026-12-21','queued','QUEUED',null,null,"
                        + "now(6)+interval 1 hour,now(6)-interval 3 minute,now(6)),"
                        + "(807,801,'2026-12-21','expired','QUEUED',null,null,"
                        + "now(6)-interval 1 minute,now(6)-interval 6 minute,now(6))");
                sql.executeUpdate("insert into command_receipt(owner_id,operation,idempotency_key,request_hash,"
                        + "response_status,response_json,created_at) values(801,'PLAN_APPLY','old-apply',"
                        + "sha2('apply|801|801|\"input-0\"',256),200,"
                        + "'{\"planId\":801,\"revisionId\":801,\"inputVersion\":0,"
                        + "\"appliedAt\":\"2026-12-21T00:00:00Z\"}',now(6))");
            } catch (java.sql.SQLException failure) {
                throw new IllegalStateException(failure);
            }
        }
    }

    @Test
    void migratedLegacyKeyReplaysBeforeActiveEligibilityAndCutoverHistoryRemains() throws Exception {
        var replay = runs.create(801, LocalDate.of(2026, 12, 21), "legacy", GENERATE);
        assertThat(replay.runId()).isEqualTo(803);
        assertThat(replay.revisionId()).isEqualTo(801);
        assertThat(replay.mode()).isEqualTo(GENERATE);
        assertThatThrownBy(() -> runs.create(801, LocalDate.of(2026, 12, 21), "new", GENERATE))
                .isInstanceOfSatisfying(AppException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("REPLAN_REQUIRED"));
        assertThat(jdbc.queryForObject("select status from planning_run where id=804", String.class))
                .isEqualTo("RUNNING");
        assertThat(jdbc.queryForObject("select error_code from planning_run where id=805", String.class))
                .isEqualTo("RUN_SUPERSEDED");
        assertThat(jdbc.queryForObject("select error_code from planning_run where id=806", String.class))
                .isEqualTo("RUN_SUPERSEDED");
        assertThat(jdbc.queryForObject("select status from planning_run where id=807", String.class))
                .isEqualTo("QUEUED");
        assertThat(runs.create(801, LocalDate.of(2026, 12, 21), "first", GENERATE).runId()).isEqualTo(804);
        assertThat(runs.create(801, LocalDate.of(2026, 12, 21), "second", GENERATE).runId()).isEqualTo(805);
        assertThat(runs.create(801, LocalDate.of(2026, 12, 21), "queued", GENERATE).runId()).isEqualTo(806);
        assertThat(runs.create(801, LocalDate.of(2026, 12, 21), "expired", GENERATE).runId()).isEqualTo(807);
        assertThat(jdbc.queryForObject("select response_status from command_receipt where owner_id=801 "
                + "and operation='PLAN_APPLY' and idempotency_key='old-apply'", Integer.class)).isEqualTo(200);
        assertThat(jdbc.queryForObject("select json_extract(response_json, '$.revisionId') from command_receipt "
                + "where owner_id=801 and operation='PLAN_APPLY' and idempotency_key='old-apply'", Integer.class))
                .isEqualTo(801);
        assertThat(jdbc.queryForObject("select active_revision_id from weekly_study_plan where id=801", Long.class))
                .isEqualTo(801);
        verifyFreshHttpContext();
    }

    private void verifyFreshHttpContext() throws Exception {
        try (var fresh = new org.springframework.boot.builder.SpringApplicationBuilder(EduMateApplication.class)
                .profiles("test").initializers(new CourseTestDatasourceInitializer())
                .run("--server.port=0", "--edumate.planning.worker-enabled=false",
                        "--app.jwt.secret-base64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")) {
            var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders
                    .webAppContextSetup((org.springframework.web.context.WebApplicationContext) fresh)
                    .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers
                            .springSecurity()).build();
            var principal = new com.uit.se.doan2.edumate.security.CurrentUser(801L, "legacy-replay", 0);
            var auth = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                    .authentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                            principal, null, java.util.List.of(
                                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                            "ROLE_USER"))));
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .post("/api/v1/plans/801/revisions/801/apply").with(auth)
                    .header("If-Match", "\"input-0\"").header("Idempotency-Key", "old-apply"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .jsonPath("$.data.revisionId").value(801));
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .get("/api/v1/planning-runs/805").with(auth))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .jsonPath("$.data.status").value("STALE"));
            var stream = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .get("/api/v1/planning-runs/805/events").with(auth)).andReturn();
            var body = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .asyncDispatch(stream)).andReturn().getResponse().getContentAsString();
            assertThat(body).contains("RUN_SUPERSEDED");
        }
    }
}
