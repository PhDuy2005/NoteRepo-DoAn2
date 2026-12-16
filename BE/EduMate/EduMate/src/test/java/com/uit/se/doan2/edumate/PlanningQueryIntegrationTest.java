package com.uit.se.doan2.edumate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = CourseTestDatasourceInitializer.class)
@Transactional
class PlanningQueryIntegrationTest {
  private static final String AUTH = "Authorization";
  private static final String INSERT_INTO = "INSERT INTO";
  private static final String PASSWORD = UUID.randomUUID().toString();
  private static final byte[] JWT_KEY = new byte[32];

  static {
    new SecureRandom().nextBytes(JWT_KEY);
  }

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper mapper;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Environment environment;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    if (!IsolatedTestDatasource.isAllowed(System.getenv("DB_URL"))) {
      throw new IllegalStateException("Expected isolated local test database");
    }
    registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(JWT_KEY));
    registry.add("BOOTSTRAP_ADMIN_USERNAME", () -> "planning_disabled");
    registry.add("BOOTSTRAP_ADMIN_PASSWORD", () -> PASSWORD);
  }

  @BeforeEach
  void verifyDatasource() throws Exception {
    try (var connection = jdbc.getDataSource().getConnection()) {
      IsolatedTestDatasource.verify(
          System.getenv("DB_URL"),
          environment.getProperty("spring.datasource.url"),
          connection.getMetaData().getURL(),
          connection.getCatalog());
    }
  }

  private String user(String username) throws Exception {
    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    mapper.writeValueAsString(
                        Map.of(
                            "username",
                            username,
                            "password",
                            PASSWORD,
                            "confirmPassword",
                            PASSWORD))))
        .andExpect(status().isCreated());
    var result =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        mapper.writeValueAsString(
                            Map.of("username", username, "password", PASSWORD))))
            .andExpect(status().isOk())
            .andReturn();
    String token =
        "Bearer "
            + mapper
                .readTree(result.getResponse().getContentAsString())
                .path("data")
                .path("accessToken")
                .asText();
    mvc.perform(
            post("/api/v1/profile")
                .header(AUTH, token)
                .header("Idempotency-Key", "profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Simulated Learner\"}"))
        .andExpect(status().isCreated());
    return token;
  }

  @Test
  void readsOwnRevisionAndHidesOtherOwnersIdentifiers() throws Exception {
    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    String username = "plan_a_" + suffix;
    String owner = user(username);
    String otherName = "plan_b_" + suffix;
    String other = user(otherName);
    Long otherId =
        jdbc.queryForObject("SELECT id FROM app_user WHERE username=?", Long.class, otherName);
    jdbc.update(
        "INSERT INTO user_role(user_id,role_id) SELECT ?,id FROM app_role WHERE code='ADMIN'",
        otherId);
    Long ownerId =
        jdbc.queryForObject("SELECT id FROM app_user WHERE username=?", Long.class, username);
    jdbc.update(
        "INSERT INTO weekly_study_plan(owner_id,week_start,created_at,updated_at) "
            + "VALUES (?,'2026-12-14',NOW(),NOW())",
        ownerId);
    Long planId =
        jdbc.queryForObject(
            "SELECT id FROM weekly_study_plan WHERE owner_id=?", Long.class, ownerId);
    jdbc.update(
        INSERT_INTO
            + " plan_revision(owner_id,plan_id,revision_no,state,source,input_version,cutoff_at,created_at,"
            + "rules_version,zone_id)"
            + " VALUES (?,?,1,'DRAFT','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        ownerId,
        planId);
    Long revisionId =
        jdbc.queryForObject("SELECT id FROM plan_revision WHERE plan_id=?", Long.class, planId);
    jdbc.update("UPDATE weekly_study_plan SET draft_revision_id=? WHERE id=?", revisionId, planId);
    jdbc.update(
        INSERT_INTO
            + " plan_revision(owner_id,plan_id,revision_no,state,source,input_version,cutoff_at,created_at,"
            + "rules_version,zone_id)"
            + " VALUES (?,?,2,'ACTIVE','GENERATE',0,NOW(),NOW(),'v1','UTC')",
        ownerId,
        planId);
    Long baseId =
        jdbc.queryForObject(
            "SELECT id FROM plan_revision WHERE plan_id=? AND revision_no=2", Long.class, planId);
    jdbc.update(
        "UPDATE plan_revision SET base_active_revision_id=? WHERE id=?", baseId, revisionId);
    jdbc.update("UPDATE weekly_study_plan SET active_revision_id=? WHERE id=?", baseId, planId);
    jdbc.update(
        "INSERT INTO course(owner_id,name,color) VALUES (?,'Simulated','#4765BC')", ownerId);
    Long courseId =
        jdbc.queryForObject("SELECT id FROM course WHERE owner_id=?", Long.class, ownerId);
    jdbc.update(
        INSERT_INTO
            + " academic_task(owner_id,course_id,title,type,deadline_at,estimated_minutes,"
            + "remaining_minutes,importance_tenths)"
            + " VALUES (?,?,'Study','OTHER','2099-01-01',60,60,10)",
        ownerId,
        courseId);
    Long taskId =
        jdbc.queryForObject("SELECT id FROM academic_task WHERE owner_id=?", Long.class, ownerId);
    jdbc.update(
        "INSERT INTO study_session(owner_id,plan_id,created_at) VALUES (?,?,NOW())",
        ownerId,
        planId);
    Long logicalId =
        jdbc.queryForObject("SELECT id FROM study_session WHERE plan_id=?", Long.class, planId);
    String insert =
        INSERT_INTO
            + " plan_session(owner_id,plan_id,revision_id,logical_session_id,task_id,start_at,end_at,"
            + "pinned,source,reason_facts,created_at)"
            + " VALUES (?,?,?,?,?,?,?,false,'RULE_BASED',?,NOW())";
    jdbc.update(
        insert,
        ownerId,
        planId,
        baseId,
        logicalId,
        taskId,
        "2026-12-14 09:00:00",
        "2026-12-14 10:00:00",
        "{\"reason\":\"fixture\"}");
    jdbc.update(
        insert,
        ownerId,
        planId,
        revisionId,
        logicalId,
        taskId,
        "2026-12-14 10:00:00",
        "2026-12-14 11:00:00",
        "{\"reason\":\"fixture\"}");
    jdbc.update(
        INSERT_INTO
            + " plan_warning(owner_id,plan_id,revision_id,code,severity,task_id,minutes,evidence_json,created_at)"
            + " VALUES (?,?,?,'SHORTFALL','WARNING',?,30,?,NOW())",
        ownerId,
        planId,
        revisionId,
        taskId,
        "{\"fixture\":true}");

    mvc.perform(get("/api/v1/weeks/2026-12-14/plan").header(AUTH, owner))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-store"))
        .andExpect(header().exists("X-Input-Version"))
        .andExpect(jsonPath("$.data.planId").value(planId))
        .andExpect(jsonPath("$.data.draftRevisionId").value(revisionId));
    mvc.perform(
            get("/api/v1/plans/{planId}/revisions/{revisionId}", planId, revisionId)
                .header(AUTH, owner))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.revisionId").value(revisionId))
        .andExpect(jsonPath("$.data.sessions").isArray())
        .andExpect(jsonPath("$.data.sessions[0].logicalSessionId").value(logicalId))
        .andExpect(jsonPath("$.data.sessions[0].reasonFacts.reason").value("fixture"))
        .andExpect(jsonPath("$.data.warnings[0].code").value("SHORTFALL"))
        .andExpect(jsonPath("$.data.warnings[0].evidence.fixture").value(true))
        .andExpect(jsonPath("$.data.diff.moved[0]").value(logicalId));
    mvc.perform(
            get("/api/v1/plans/{planId}/revisions/{revisionId}", planId, revisionId)
                .header(AUTH, other))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/v1/weeks/2026-12-14/plan").header(AUTH, other))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.planId").doesNotExist());
    mvc.perform(get("/api/v1/plans/{planId}/revisions/{revisionId}", planId, revisionId))
        .andExpect(status().isUnauthorized());
    jdbc.update(
        "INSERT INTO weekly_study_plan(owner_id,week_start,created_at,updated_at) "
            + "VALUES (?,'2026-12-21',NOW(),NOW())",
        ownerId);
    Long otherPlan =
        jdbc.queryForObject(
            "SELECT id FROM weekly_study_plan WHERE owner_id=? AND week_start='2026-12-21'",
            Long.class,
            ownerId);
    mvc.perform(
            get("/api/v1/plans/{planId}/revisions/{revisionId}", otherPlan, revisionId)
                .header(AUTH, owner))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/v1/weeks/2026-12-15/plan").header(AUTH, owner))
        .andExpect(status().isBadRequest());
  }
}
